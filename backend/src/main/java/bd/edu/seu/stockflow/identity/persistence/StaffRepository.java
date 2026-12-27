package bd.edu.seu.stockflow.identity.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface StaffRepository extends JpaRepository<Staff,Long> {
    Optional<Staff> findByLogin(String login);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Staff s where s.id=:id")
    Optional<Staff> lock(@Param("id") long id);
}
