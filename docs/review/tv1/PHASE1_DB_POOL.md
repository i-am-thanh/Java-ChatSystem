# Ghép pool PostgreSQL — TV1/TV3, 30/11/2026

Test 20 LOGIN đồng thời với pool tích hợp Hibernate, `db.poolSize=10`, đã trả
HibernateException cho 10 request. Cùng test sau thay HikariCP: 20/20 đăng nhập thành công,
20 cặp login_history/app_open_events được ghi; đóng client dọn đủ phiên và trạng thái offline.

TV1 thay cấu hình trong `HibernateUtil` của Thành, thêm `hibernate-hikaricp` 6.6.3.Final
cùng phiên bản ORM vào `server/pom.xml`. API registerEntity/init/inTransaction/shutdown giữ
nguyên. Hikari maximumPoolSize đọc `db.poolSize`, minimumIdle=1, connectionTimeout=5000ms.
Không tăng số kết nối để làm test qua, không thay POM cha hay cấu hình mật khẩu.

Thông báo kỹ thuật này được ghi trong tài liệu Phase 1 trước khi chỉnh cấu hình; đây là bản ghi
bàn giao trong repo, chưa có xác nhận Thành/Trang đã đọc và không có tin nhắn gửi bên ngoài.

Validation: PostgresConcurrentLoginTest 1/1; toàn reactor 164/164, failures/errors/skipped=0.
[Bằng chứng](evidence/phase1/15-concurrent.txt).
Tích hợp theo [Hibernate ORM 6.6 HikariCP](https://docs.hibernate.org/orm/6.6/userguide/html_single/#database-connectionprovider-hikari).
