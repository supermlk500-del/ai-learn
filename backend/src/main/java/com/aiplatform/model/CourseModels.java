package com.aiplatform.model;

import java.util.ArrayList;
import java.util.List;

public class CourseModels {
    public static class Category {
        public Long id;
        public String name;
        public int levelRequired;

        public Category() {}
        public Category(Long id, String name, int levelRequired) {
            this.id = id;
            this.name = name;
            this.levelRequired = levelRequired;
        }
    }

    public static class Course {
        public Long id;
        public String courseCode;
        public Long categoryId;
        public String categoryName;
        public String title;
        public String description;
        public int difficulty;
        public int progress;
        public int totalExperience;
        public List<Chapter> chapters = new ArrayList<>();

        public Course() {}
    }

    public static class Chapter {
        public Long id;
        public String chapterCode;
        public String title;
        public String description;
        public int progress;
        public List<Resource> resources = new ArrayList<>();

        public Chapter() {}
    }

    public static class Resource {
        public Long id;
        public Long chapterId;
        public String type;
        public String title;
        public String fileName;
        public Long fileResourceId;
        public int difficulty;
        public int experience;
        public int sortOrder;
        public String questionStem;
        public String optionA;
        public String optionB;
        public String optionC;
        public String optionD;
        public String correctAnswer;
        public String explanation;
        public Integer lastScore;
        public String completedAt;
        public String lastLearnedAt;
        public boolean completed;
        public boolean rewarded;
        public boolean locked;

        public Resource() {}

        public Resource(Long id, String type, String title, String fileName, int difficulty, int experience) {
            this.id = id;
            this.type = type;
            this.title = title;
            this.fileName = fileName;
            this.difficulty = difficulty;
            this.experience = experience;
        }
    }
}
