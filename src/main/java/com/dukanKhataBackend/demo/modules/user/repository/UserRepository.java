
package com.dukanKhataBackend.demo.modules.user.repository;

import com.dukanKhataBackend.demo.modules.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository
        extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.id = :id")
    Optional<User> lockAccount(@org.springframework.data.repository.query.Param("id") Long id);

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    boolean existsByEmail(String email);
}
