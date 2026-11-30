package vn.chat.server.entity;

import jakarta.persistence.*;
import vn.chat.common.enums.*;
import vn.chat.common.model.User;
import java.time.*;

/** Entity nội bộ server; không serialize passwordHash ra mạng. TV1 sở hữu bảng users. */
@Entity @Table(name = "users")
public class AccountEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false, length = 50) public String username;
    @Column(name = "password_hash", nullable = false, length = 255) public String passwordHash;
    @Column(name = "full_name", nullable = false, length = 100) public String fullName;
    @Column(length = 255) public String address;
    @Column(name = "date_of_birth") public LocalDate birthDate;
    @Enumerated(EnumType.STRING) public Gender gender;
    @Column(nullable = false, length = 100) public String email;
    @Enumerated(EnumType.STRING) public AccountStatus status = AccountStatus.ACTIVE;
    @Enumerated(EnumType.STRING) public UserRole role = UserRole.USER;
    @Column(name = "is_online") public boolean online;
    @Column(name = "created_at") public Instant createdAt = Instant.now();
    @Column(name = "updated_at") public Instant updatedAt = Instant.now();

    public AccountEntity() { }

    public User snapshot() {
        User user = new User(id, username, null, fullName, address, birthDate, gender, email, status);
        user.setRole(role);
        user.setOnline(online);
        user.setCreatedAt(createdAt.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDateTime());
        user.setUpdatedAt(updatedAt.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDateTime());
        return user;
    }
}
