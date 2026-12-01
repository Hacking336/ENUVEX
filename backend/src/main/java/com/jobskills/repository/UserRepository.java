package com.jobskills.repository;

import com.jobskills.model.User;
import com.jobskills.model.enums.UserType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    List<User> findByUserType(UserType userType);
    long countByUserType(UserType userType);
    Optional<User> findFirstByUserType(UserType userType);
    long countByUserTypeAndIsVerified(UserType userType, boolean isVerified);
    long countByUserTypeAndIsActiveTrue(UserType userType);
    long countByIsActiveFalse();

    /** One query for every role's total, instead of one query per role. */
    @Query("select u.userType, count(u) from User u group by u.userType")
    List<Object[]> countGroupedByUserType();
}