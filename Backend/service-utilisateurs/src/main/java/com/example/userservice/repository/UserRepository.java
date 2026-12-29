package com.example.userservice.repository;
import com.example.userservice.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;
public interface UserRepository extends JpaRepository<User,Long>{
 Optional<User> findByEmail(String email); boolean existsByEmail(String email); long countByRoleId(Long id);
 @Query("select u from User u join fetch u.role where (:role is null or u.role.name=:role) and (:status is null or u.status=:status)") Page<User> search(@Param("role") RoleName role,@Param("status") UserStatus status,Pageable pageable);
 @Query("select u from User u join fetch u.role r left join fetch u.technicianProfile where r.name=com.example.userservice.entity.RoleName.TECHNICIAN and u.status=com.example.userservice.entity.UserStatus.ACTIVE")
 List<User> findActiveTechnicians();
 long countByStatus(UserStatus status);
 @Query("select count(u) from User u where u.role.name=:role") long countByRoleName(@Param("role") RoleName role);
 @Query("select count(t) from TechnicianProfile t where t.availability=:availability and t.user.status=com.example.userservice.entity.UserStatus.ACTIVE") long countTechniciansByAvailability(@Param("availability") Availability availability);
}
