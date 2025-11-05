package com.ssafy.backend.domain.chat.dto;

public class Message {
    private String role;
    private String content;

    // 기본 생성자
    public Message() {}

    public Message(String role, String content) {
        this.role = role;
        this.content = content;
    }

    public String getRole() { return role; }
    public String getContent() { return content; }
}
