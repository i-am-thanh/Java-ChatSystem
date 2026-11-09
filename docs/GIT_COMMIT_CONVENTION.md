# 📌 QUY ƯỚC COMMIT GIT CHO NHÓM (GIT COMMIT CONVENTION)
**Đồ án môn học:** Lập trình ứng dụng Java - HCMUS  
*(Quy chuẩn đã được ghim thống nhất cho toàn bộ thành viên trong nhóm)*

---

## 1. Cú pháp Commit chuẩn

```text
[Name] <type>(module): .........
```

### 🔹 Ví dụ chuẩn của nhóm:
```text
VD: [Thành] fix(chat): sửa lỗi không tự cuốn tin nhắn
```

---

## 2. Bảng Phân Loại `<type>` (11 Types Chuẩn)

| Type | Mục đích | Khi nào dùng? |
| :--- | :--- | :--- |
| **`feat`** | Feature | Thêm tính năng/logic nghiệp vụ mới |
| **`fix`** | Bug Fix | Sửa lỗi logic hoặc lỗi hiển thị |
| **`ui`** | UI/UX (Custom) | Thiết kế, căn chỉnh giao diện Swing/FlatLaf |
| **`refactor`** | Refactor | Viết lại code cho sạch/tối ưu cấu trúc mà không đổi chức năng |
| **`perf`** | Performance | Cải thiện tốc độ xử lý, bộ nhớ, thuật toán |
| **`test`** | Testing | Viết thêm hoặc sửa đổi Unit Test (JUnit 5) |
| **`build`** | Build System | Sửa `pom.xml`, nâng version dependencies, plugin build |
| **`ci`** | CI/CD | Cấu hình GitHub Actions, tự động test/build |
| **`docs`** | Documentation | Viết báo cáo `.md`, tài liệu Word/PDF, cập nhật README |
| **`style`** | Code Style | Format code, tab/space, chuẩn coding convention (không đổi logic) |
| **`chore`** | Maintenance | Các việc lặt vặt khác (.gitignore, dọn file rác, đổi tên thư mục) |

---

## 3. Gợi ý `(module)` theo phân công 3 thành viên

| Thành viên | Trách nhiệm chính | Danh sách `(module)` gợi ý |
| :--- | :--- | :--- |
| **TV1** *(Thành)* | Xác thực, Tài khoản, Bạn bè, Admin User | `(auth)`, `(profile)`, `(friend)`, `(admin-user)`, `(login-log)` |
| **TV2** | Chat 1-1, Tìm kiếm tin nhắn, Quản lý nhóm chat | `(chat)`, `(msg-search)`, `(group)`, `(admin-group)`, `(e2ee)` |
| **TV3** | AI Gợi ý tin nhắn, Báo cáo Spam, Thống kê, Database | `(ai-assist)`, `(spam)`, `(stats-reg)`, `(stats-friend)`, `(stats-act)`, `(db)` |

---

## 4. Các ví dụ commit thực tế của nhóm

```bash
# Ví dụ của Thành (TV1)
git commit -m "[Thành] ui(auth): thiết kế giao diện đăng nhập LoginFrame U01"
git commit -m "[Thành] feat(auth): kiểm tra mật khẩu mạnh và chống brute-force"
git commit -m "[Thành] test(auth): viết unit test kiểm tra đăng nhập AccountBUS"

# Ví dụ của TV2
git commit -m "[TV2] fix(chat): sửa lỗi không tự cuốn tin nhắn"
git commit -m "[TV2] feat(group): giới hạn tối đa 3 admin trong nhóm chat"
git commit -m "[TV2] ui(chat): hiển thị bong bóng tin nhắn người gửi người nhận"

# Ví dụ của TV3
git commit -m "[TV3] feat(stats): vẽ biểu đồ đăng ký mới bằng JFreeChart A06"
git commit -m "[TV3] ui(ai-assist): thiết kế popup gợi ý tin nhắn thông minh U12"
git commit -m "[TV3] docs(db): tạo script PostgreSQL 01_accounts_social.sql"
```

---

## 5. Lệnh xem Git Log đẹp mắt cho nhóm

Cấu hình alias để xem lịch sử Git dạng cây trực quan có màu sắc:
```powershell
git config --global alias.lg "log --graph --pretty=format:'%C(yellow)%h%Creset -%C(auto)%d%Creset %s %Cgreen(%cr) %C(bold blue)<%an>%Creset' --abbrev-commit"
```
Khi cần xem chỉ cần gõ:
```bash
git lg
```

