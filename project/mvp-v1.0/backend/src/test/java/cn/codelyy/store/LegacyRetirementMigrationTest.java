package cn.codelyy.store;
import cn.codelyy.store.config.LegacyRetirementMigration.RetirementData;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.junit.jupiter.api.Assertions.*;
class LegacyRetirementMigrationTest {
    private DriverManagerDataSource database() {
        return new DriverManagerDataSource("jdbc:h2:mem:migration-" + java.util.UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
    }
    @Test void emptyDatabaseAndRepeatedMigrationAreSafe() throws Exception {
        var data = database(); var migration = new RetirementData(data);
        migration.migrate(); migration.migrate();
    }
    @Test void archiveRowsNormalizeEnumsAndAllowRegistrationWithoutOldLocation() throws Exception {
        var data = database();
        try(var c=data.getConnection();var sql=c.createStatement()) {
            sql.execute("create table products(id bigint primary key, stock int, status enum('ON_SALE','DELISTED','IN_TRADE','MANUALLY_FROZEN'), active_slot varchar unique)");
            sql.execute("insert into products values(1,3,'IN_TRADE','A'),(2,0,'MANUALLY_FROZEN',null),(3,2,'DELISTED',null)");
            sql.execute("create table customer_accounts(id bigint primary key, default_location varchar not null)");
            sql.execute("insert into customer_accounts values(1,'历史地点')");
            sql.execute("create table purchase_intents(id bigint primary key, product_id bigint references products(id), customer_id bigint references customer_accounts(id), name varchar)");
            sql.execute("insert into purchase_intents values(1,1,1,'历史记录')");
        }
        var migration = new RetirementData(data); migration.migrate(); migration.migrate();
        try(var c=data.getConnection();var sql=c.createStatement()) {
            try(var rs=sql.executeQuery("select status from products order by id")) {
                assertTrue(rs.next()); assertEquals("ON_SALE",rs.getString(1));
                assertTrue(rs.next()); assertEquals("DELISTED",rs.getString(1));
                assertTrue(rs.next()); assertEquals("DELISTED",rs.getString(1));
            }
            try(var rs=sql.executeQuery("select name from purchase_intents_archive")) {assertTrue(rs.next());assertEquals("历史记录",rs.getString(1));assertFalse(rs.next());}
            assertThrows(java.sql.SQLException.class,()->sql.executeQuery("select * from purchase_intents"));
            assertThrows(java.sql.SQLException.class,()->sql.executeQuery("select active_slot from products"));
            assertThrows(java.sql.SQLException.class,()->sql.executeUpdate("update products set status='IN_TRADE' where id=1"));
            sql.executeUpdate("insert into customer_accounts(id) values(2)");
            try(var rs=sql.executeQuery("select default_location from customer_accounts where id=1")){assertTrue(rs.next());assertEquals("历史地点",rs.getString(1));}
        }
    }
    @Test void conflictingArchivesFailBeforeChangingEitherTable() throws Exception {
        var data=database();
        try(var c=data.getConnection();var sql=c.createStatement()) {
            sql.execute("create table purchase_intents(id bigint)");sql.execute("insert into purchase_intents values(1)");
            sql.execute("create table purchase_intents_archive(id bigint)");sql.execute("insert into purchase_intents_archive values(2)");
        }
        assertThrows(java.sql.SQLException.class,()->new RetirementData(data).migrate());
        try(var c=data.getConnection();var sql=c.createStatement();var rs=sql.executeQuery("select count(*) from purchase_intents union all select count(*) from purchase_intents_archive")){
            assertTrue(rs.next());assertEquals(1,rs.getInt(1));assertTrue(rs.next());assertEquals(1,rs.getInt(1));
        }
    }
}
