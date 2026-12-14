package com.joelfinance.repositories;
import com.joelfinance.entities.PmNote;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmNoteRepository extends JpaRepository<PmNote, UUID> {
    List<PmNote> findByProject_IdOrderByUpdatedAtDesc(UUID projectId);
    Optional<PmNote> findByIdAndProject_User_Id(UUID id, UUID userId);
}
