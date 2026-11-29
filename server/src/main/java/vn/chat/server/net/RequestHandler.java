package vn.chat.server.net;

import vn.chat.common.protocol.Packet;

/**
 * Hợp đồng xử lý 1 mã lệnh (command) trong Dispatcher phía Server.
 * TV1 (auth/friend), TV2 (chat/group), TV3 (admin/spam/stats/llm) cùng đăng ký theo interface này.
 */
@FunctionalInterface
public interface RequestHandler {
    Packet handle(RequestContext context, Packet request) throws Exception;
}
