# SƠ ĐỒ THIẾT KẾ CƠ SỞ DỮ LIỆU (DATABASE ERD)

```mermaid
erDiagram
    USERS ||--o{ FRIEND_REQUESTS : "sends/receives"
    USERS ||--o{ FRIENDSHIPS : "participates"
    USERS ||--o{ BLOCKS : "blocks"
    USERS ||--o{ CONVERSATION_MEMBERS : "belongs_to"
    USERS ||--o{ MESSAGES : "sends"
    USERS ||--o{ MESSAGE_RECEIPTS : "receives/reads"
    USERS ||--o{ MESSAGE_DELETIONS : "deletes_for_me"
    USERS ||--o{ LOGIN_HISTORY : "records"
    USERS ||--o{ APP_OPEN_EVENTS : "triggers"
    USERS ||--o{ SPAM_REPORTS : "reports/reported"
    USERS ||--o{ GROUP_EVENTS : "acts_on"

    CONVERSATIONS ||--o{ CONVERSATION_MEMBERS : "contains"
    CONVERSATIONS ||--o{ MESSAGES : "contains"
    CONVERSATIONS ||--o{ GROUP_EVENTS : "logs"
    MESSAGES ||--o{ MESSAGE_DELETIONS : "deleted_by"
    MESSAGES ||--o{ MESSAGE_RECEIPTS : "receipt_for"
    MESSAGES ||--o{ SPAM_REPORTS : "evidence"

    USERS {
        bigint id PK
        varchar username UK
        varchar password_hash
        varchar role "USER hoặc ADMIN; quyền hệ thống"
        varchar full_name
        varchar address
        date date_of_birth
        varchar gender
        varchar email UK
        varchar status
        boolean is_online
        timestamp created_at
        timestamp updated_at
    }

    FRIEND_REQUESTS {
        bigint id PK
        bigint sender_id FK
        bigint receiver_id FK
        varchar status
        timestamp created_at
    }

    BLOCKS {
        bigint id PK
        bigint blocker_id FK
        bigint blocked_id FK
        timestamp created_at
    }

    LOGIN_HISTORY {
        bigint id PK
        bigint user_id FK
        varchar username
        varchar full_name
        varchar ip_address
        varchar device_info
        timestamp login_time
    }

    APP_OPEN_EVENTS {
        bigint id PK
        bigint user_id FK
        timestamp opened_at
    }

    MESSAGE_DELETIONS {
        bigint id PK
        bigint message_id FK
        bigint user_id FK
        timestamp deleted_at
    }

    MESSAGE_RECEIPTS {
        bigint message_id PK, FK
        bigint recipient_id PK, FK
        timestamp delivered_at
        timestamp read_at
    }

    FRIENDSHIPS {
        bigint id PK
        bigint user1_id FK
        bigint user2_id FK
        timestamp created_at
    }

    CONVERSATIONS {
        bigint id PK
        varchar name
        varchar type
        boolean is_encrypted
        timestamp created_at
        timestamp updated_at
    }

    CONVERSATION_MEMBERS {
        bigint id PK
        bigint conversation_id FK
        bigint user_id FK
        varchar role
        timestamp joined_at
        timestamp cleared_before
        timestamp left_at
    }

    GROUP_EVENTS {
        bigint id PK
        bigint conversation_id FK
        bigint actor_id FK
        bigint target_id FK
        varchar event_type
        text content
        timestamp created_at
    }

    MESSAGES {
        bigint id PK
        bigint conversation_id FK
        bigint sender_id FK
        text content
        timestamp recalled_at
        bigint recalled_by FK
        timestamp created_at
    }

    SPAM_REPORTS {
        bigint id PK
        bigint reporter_id FK
        bigint reported_user_id FK
        bigint message_id FK
        text reason
        varchar status
        timestamp reported_at
    }
```

