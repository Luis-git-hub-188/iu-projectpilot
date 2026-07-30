package de.iu.projectpilot.repository;

import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Project;
import de.iu.projectpilot.domain.Task;
import de.iu.projectpilot.domain.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface TaskRepository extends JpaRepository<Task, Long> {
    List<Task> findByProject(Project project);
    List<Task> findByProjectAndStatus(Project project, TaskStatus status);
    long countByProject(Project project);
    long countByProjectAndStatus(Project project, TaskStatus status);
    boolean existsByAssignee(AppUser assignee);
    boolean existsByCreatedBy(AppUser createdBy);
}
