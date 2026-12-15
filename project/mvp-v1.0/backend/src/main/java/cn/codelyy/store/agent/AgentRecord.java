package cn.codelyy.store.agent;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "agent_records")
public class AgentRecord {
    @Id @Column(length = 100) String id;
    @Column(nullable = false, length = 24) String kind;
    @Lob @Column(nullable = false) String payload;
    Instant expiresAt;
    protected AgentRecord() {}
    AgentRecord(String id, String kind, String payload, Instant expiresAt) {
        this.id = id;
        this.kind = kind;
        this.payload = payload;
        this.expiresAt = expiresAt;
    }
}
