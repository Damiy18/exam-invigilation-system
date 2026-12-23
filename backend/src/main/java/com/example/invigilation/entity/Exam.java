package com.example.invigilation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDate;
import java.time.LocalTime;

@TableName("exam")
public class Exam {
    @TableId(type = IdType.AUTO)
    private Long id;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String subject;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate examDate;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalTime startTime;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalTime endTime;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long classroomId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String className;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer needCount;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long roundId;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public LocalDate getExamDate() { return examDate; }
    public void setExamDate(LocalDate examDate) { this.examDate = examDate; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public Long getClassroomId() { return classroomId; }
    public void setClassroomId(Long classroomId) { this.classroomId = classroomId; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
    public Integer getNeedCount() { return needCount; }
    public void setNeedCount(Integer needCount) { this.needCount = needCount; }
    public Long getRoundId() { return roundId; }
    public void setRoundId(Long roundId) { this.roundId = roundId; }
}
