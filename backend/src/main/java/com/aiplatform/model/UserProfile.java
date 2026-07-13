package com.aiplatform.model;

public class UserProfile {
    public Long id;
    public String nickname;
    public String phone;
    public String school;
    public String college;
    public String role;
    public int level;
    public int experience;
    public String levelName;

    public UserProfile() {
    }

    public UserProfile(Long id, String nickname, String phone, String school, String college,
                       String role, int level, int experience, String levelName) {
        this.id = id;
        this.nickname = nickname;
        this.phone = phone;
        this.school = school;
        this.college = college;
        this.role = role;
        this.level = level;
        this.experience = experience;
        this.levelName = levelName;
    }
}
