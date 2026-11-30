package vn.chat.user.app;

import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.gui.account.LoginFrame;
import vn.chat.user.gui.account.LoginState;
import vn.chat.user.gui.account.RegisterDialog;
import vn.chat.user.gui.account.RegisterState;
import vn.chat.user.gui.account.ForgotPasswordDialog;
import vn.chat.user.gui.account.ForgotPasswordState;
import vn.chat.user.gui.account.ProfileDialog;
import vn.chat.user.gui.account.ProfileState;
import vn.chat.user.bus.AccountBUS;
import vn.chat.user.gui.friend.FriendState;
import vn.chat.user.gui.friend.RequestState;
import vn.chat.user.gui.friend.SearchState;
import vn.chat.user.gui.friend.U08State;
import vn.chat.user.navigation.MainFrame;

import javax.swing.*;

public class UserApp {

    public static void main(String[] args) {
        // 1. Initialize Modern FlatLaf Look and Feel
        AppTheme.setup();

        // Chỉ seed mock khi gọi rõ chế độ preview bằng --*-state=.
        boolean preview=java.util.Arrays.stream(args).anyMatch(arg->arg.startsWith("--")&&arg.contains("-state="));
        if(preview){vn.chat.user.net.ClientRuntime.disable();MockDataSeeder.seedIfEmpty();}
        else {
            java.nio.file.Path config=java.nio.file.Path.of("config.properties");
            for(String arg:args)if(arg.startsWith("--config="))config=java.nio.file.Path.of(arg.substring(9));
            try{vn.chat.user.net.ClientRuntime.enable(config);}
            catch(Exception error){SwingUtilities.invokeLater(()->JOptionPane.showMessageDialog(null,"Không đọc được cấu hình TLS client. Kiểm tra config.properties.","Cấu hình",JOptionPane.ERROR_MESSAGE));return;}
        }

        LoginState initialState = LoginState.fromArgs(args);
        RegisterState registerState = RegisterState.fromArgs(args);
        ForgotPasswordState forgotState = ForgotPasswordState.fromArgs(args);
        ProfileState profileState = ProfileState.fromArgs(args);
        FriendState friendState = FriendState.fromArgs(args);
        RequestState requestState = RequestState.fromArgs(args);
        SearchState searchState = SearchState.fromArgs(args);
        U08State u08State = U08State.fromArgs(args);

        // 3. Launch Login Frame on EDT
        SwingUtilities.invokeLater(() -> {
            if (u08State != null) {
                var user = new AccountBUS().login("nguyenvana", "Pass@123").orElseThrow();
                new MainFrame(user, u08State).setVisible(true);
                return;
            }
            if (searchState != null) {
                var user = new AccountBUS().login("nguyenvana", "Pass@123").orElseThrow();
                new MainFrame(user, searchState).setVisible(true);
                return;
            }
            if (requestState != null) {
                var user = new AccountBUS().login("nguyenvana", "Pass@123").orElseThrow();
                new MainFrame(user, requestState).setVisible(true);
                return;
            }
            if (friendState != null) {
                var user = new AccountBUS().login("nguyenvana", "Pass@123").orElseThrow();
                new MainFrame(user, friendState).setVisible(true);
                return;
            }
            if (profileState != null) {
                var user = new AccountBUS().login("nguyenvana", "Pass@123").orElseThrow();
                new ProfileDialog(null, user, profileState).setVisible(true);
                return;
            }
            LoginFrame loginFrame = new LoginFrame(initialState);
            loginFrame.setVisible(true);
            if (registerState != null) new RegisterDialog(loginFrame, registerState).setVisible(true);
            if (forgotState != null) new ForgotPasswordDialog(loginFrame, forgotState).setVisible(true);
        });
    }
}

