package vn.chat.admin.gui.statistics;

import javax.swing.SwingWorker;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * Chạy truy vấn thống kê ngoài EDT (gọi server có thể mất tới vài giây) rồi trả kết quả về EDT.
 * Màn hình tự giữ số thứ tự yêu cầu để bỏ kết quả của lần tải cũ.
 * Phân công: [TV3]
 */
public final class BackgroundLoad {

    private BackgroundLoad() {
    }

    public static <T> void run(Callable<T> work, Consumer<T> success, Consumer<Throwable> failure) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return work.call();
            }

            @Override
            protected void done() {
                T value;
                try {
                    value = get();
                } catch (ExecutionException e) {
                    failure.accept(e.getCause() == null ? e : e.getCause());
                    return;
                } catch (Exception e) {
                    failure.accept(e);
                    return;
                }
                success.accept(value);
            }
        }.execute();
    }

    /** Thông điệp hiển thị cho người dùng; RemoteFailure của AdminRuntime đã là tiếng Việt. */
    public static String message(Throwable error) {
        String text = error == null ? null : error.getMessage();
        return text == null || text.isBlank() ? "Không tải được dữ liệu thống kê. Vui lòng thử lại." : text;
    }
}
