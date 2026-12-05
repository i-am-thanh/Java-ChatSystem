# Rà tích hợp Phase 1 — 05/12/2026

Mốc bắt đầu: main 56bdb88 (code Trang/Thành kéo về). TV1 kiểm tra và nối các phần đang có,
không tự mở rộng SMTP/E2EE/U10/A03 của Phase 2. Giữ các DAO/handler và giao thức hiện hữu.

Các điểm cần sửa đã thấy trước khi chỉnh: LlmService khởi tạo HttpClient làm ServerApp lỗi
trên Windows khi selector/UnixDomainSockets không hoạt động; U12 còn GUI trình bày chưa nối BUS;
ACCOUNT_LOCKED cần đóng runtime/worker theo đúng phiên. Những thay đổi ghép ở ClientRuntime,
ChatPanel và dialog U12 được ghi tại đây để Trang/Thành rà soát; không gửi thông báo bên ngoài.
Mỗi đầu việc được kiểm thử, ghi AI log TV1 và commit riêng theo quy tắc [Vy].

- **Khôi phục khởi động server và HTTP LLM sau ghép Phase 1**: 18 test PostgreSQL/TLS qua: LLM HTTP local, lỗi HTTP, escape output; login/chat và server TV3 hồi quy qua; không gọi dịch vụ AI ngoài. [Bằng chứng](evidence/integration-2026-12-05/01-llm-transport.txt).

- **Nối thu hồi phiên Admin với runtime User/chat**: 4/4 test PostgreSQL/TLS mới qua: Admin khóa User/Admin, notification cũ không ảnh hưởng login mới, shutdown dọn online; hồi quy login/delivery/DTO chat 14 test qua. [Bằng chứng](evidence/integration-2026-12-05/02-sessions.txt).

- **Nối báo cáo spam từ Chat tới Admin A04**: 7/7 test PostgreSQL/TLS qua: GUI xác nhận gửi, BUS tới Admin, chống trùng và minh chứng riêng tư/xóa/clear; 4 test TV3 hồi quy qua trong cùng lượt. [Bằng chứng](evidence/integration-2026-12-05/03-spam-integration.txt).

- **Nối trợ lý AI với bản nháp ChatPanel**: 6/6 test PostgreSQL/TLS/HTTP qua và 4 test BUS User hồi quy qua; HTTP fixture chậm 11 giây vẫn nhận gợi ý, EDT hoạt động; GUI LIVE_API/fallback đã xem ảnh; áp dụng không thêm tin nhắn, BUS cũ không dùng phiên mới; không gọi API ngoài. [Bằng chứng](evidence/integration-2026-12-05/04-llm-gui.txt).

- **Kiểm tra giao diện Admin với dữ liệu PostgreSQL sau ghép**: 1/1 test PostgreSQL/TLS/Swing qua: tài khoản tạo mới trên server hiện qua Admin BUS, nhật ký và spam đọc DB, đủ 8 màn Admin hiển thị; đã xem ảnh A04 chạy thật. [Bằng chứng](evidence/integration-2026-12-05/05-admin-gui.txt).

- **Sửa bộ chạy thử hai UserApp tương thích JDK hiện tại**: 2/2 test ba JVM/PostgreSQL/TLS qua: ServerApp production, hai UserApp online/offline/READ, lịch sử 27 tin không trùng, vòng đời listener, nhóm và quyền admin, mất kết nối; không dùng mock relay. [Bằng chứng](evidence/integration-2026-12-05/06-two-user-apps.txt).
