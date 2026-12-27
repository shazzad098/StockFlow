package bd.edu.seu.stockflow.platform.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@MappedSuperclass
public abstract class CreatedEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    protected Long id;
    @Column(name="created_at", updatable=false, insertable=false)
    protected Instant createdAt;

    public Long id() { return id; }
}
