package vn.chat.user.e2ee;

import com.sun.jna.Platform;
import com.sun.jna.platform.win32.Crypt32Util;
import com.sun.jna.platform.win32.WinCrypt;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** DPAPI CurrentUser only. Never uses machine scope or a plaintext fallback. */
final class WindowsKeyProtector {
    static void requireAvailable()throws IOException{
        if(!Platform.isWindows())throw new IOException("KEYSTORE_ERROR: mở kho tự động chỉ hỗ trợ Windows; không có fallback lưu khóa thường.");
    }
    static byte[] protect(byte[] key,String binding)throws IOException{
        requireAvailable();try{return Crypt32Util.cryptProtectData(key,entropy(binding),WinCrypt.CRYPTPROTECT_UI_FORBIDDEN,"ChatSystem E2EE vault",null);}
        catch(RuntimeException|LinkageError e){throw new IOException("KEYSTORE_ERROR: Windows không bảo vệ được khóa kho.",e);}
    }
    static byte[] unprotect(byte[] blob,String binding)throws IOException{
        requireAvailable();try{return Crypt32Util.cryptUnprotectData(blob,entropy(binding),WinCrypt.CRYPTPROTECT_UI_FORBIDDEN,null);}
        catch(RuntimeException|LinkageError e){throw new IOException("KEYSTORE_ERROR: không mở được khóa kho trên tài khoản Windows này; không tạo khóa thay thế.",e);}
    }
    private static byte[] entropy(String binding){return ("ChatSystem/DPAPI/v2:"+binding).getBytes(StandardCharsets.UTF_8);}
}
