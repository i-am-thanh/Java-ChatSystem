package vn.chat.server.handler.auth;

import org.hibernate.exception.ConstraintViolationException;
import java.util.Locale;

final class IdentityConstraints {
    private IdentityConstraints() { }
    static RuntimeException translate(RuntimeException error) {
        for(Throwable cause=error;cause!=null;cause=cause.getCause()){
            if(cause instanceof ConstraintViolationException violation){
                String name=String.valueOf(violation.getConstraintName()).toLowerCase(Locale.ROOT);
                if(name.contains("username"))return new BusinessError("DUPLICATE_USERNAME","Username đã được sử dụng.");
                if(name.contains("email"))return new BusinessError("DUPLICATE_EMAIL","Email đã được sử dụng.");
                return new BusinessError("CONFLICT","Dữ liệu đã thay đổi. Vui lòng thử lại.");
            }
        }
        return error;
    }
}
