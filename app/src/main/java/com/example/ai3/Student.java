package com.example.ai3;

public class Student {
    public final String name;
    public final String phone;
    public final String id;
    public final String email;

    // backward-compatible constructor (no email)
    public Student(String name, String phone, String id) {
        this(name, phone, id, "");
    }

    public Student(String name, String phone, String id, String email) {
        this.name = name;
        this.phone = phone;
        this.id = id;
        this.email = email != null ? email : "";
    }
}
