package vn.chat.common.model;

import java.io.Serializable;
import java.time.LocalDateTime;

public class LoginHistory implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long userId;
    private String username;
    private String fullName;
    private String ipAddress;
    private String deviceInfo;
    private LocalDateTime loginTime;

    public LoginHistory() {
        this.loginTime = LocalDateTime.now();
    }

    public LoginHistory(Long id, Long userId, String username, String fullName, String ipAddress,
                        String deviceInfo, LocalDateTime loginTime) {
        this.id = id;
        this.userId = userId;
        this.username = username;
        this.fullName = fullName;
        this.ipAddress = ipAddress;
        this.deviceInfo = deviceInfo;
        this.loginTime = loginTime != null ? loginTime : LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public String getDeviceInfo() {
        return deviceInfo;
    }

    public void setDeviceInfo(String deviceInfo) {
        this.deviceInfo = deviceInfo;
    }

    public LocalDateTime getLoginTime() {
        return loginTime;
    }

    public void setLoginTime(LocalDateTime loginTime) {
        this.loginTime = loginTime;
    }
}

