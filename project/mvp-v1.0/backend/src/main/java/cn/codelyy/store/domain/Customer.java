package cn.codelyy.store.domain;
import jakarta.persistence.*;
import java.time.LocalDateTime;
@Entity
@Table(name="customer_accounts",uniqueConstraints=@UniqueConstraint(name="uk_customer_username_key",columnNames="username_key"))
public class Customer {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false,length=32) private String username;
    @Column(name="username_key",nullable=false,length=32) private String usernameKey;
    @Column(name="password_hash",nullable=false,length=256) private String passwordHash;
    @Column(nullable=false,length=30) private String phone;
    @Column(name="created_at",nullable=false) private LocalDateTime createdAt;
    @PrePersist void onCreate(){createdAt=LocalDateTime.now();}
    @Column(length=254, unique=true) private String email;
    private Boolean agentUnclaimed;
    public String getEmail(){return email;}
    public void setEmail(String value){email=value;}
    public boolean isAgentUnclaimed(){return Boolean.TRUE.equals(agentUnclaimed);}
    public void setAgentUnclaimed(boolean value){agentUnclaimed=value;}
    public Long getId(){return id;}
    public String getUsername(){return username;} public void setUsername(String v){username=v;}
    public String getUsernameKey(){return usernameKey;} public void setUsernameKey(String v){usernameKey=v;}
    public String getPasswordHash(){return passwordHash;} public void setPasswordHash(String v){passwordHash=v;}
    public String getPhone(){return phone;} public void setPhone(String v){phone=v;}
    public LocalDateTime getCreatedAt(){return createdAt;}
}
