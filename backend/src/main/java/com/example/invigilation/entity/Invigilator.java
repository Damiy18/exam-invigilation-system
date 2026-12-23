package com.example.invigilation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("invigilator")
public class Invigilator {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long examId;
    private Long teacherId;
    private Integer isChief;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getExamId() { return examId; }
    public void setExamId(Long examId) { this.examId = examId; }
    public Long getTeacherId() { return teacherId; }
    public void setTeacherId(Long teacherId) { this.teacherId = teacherId; }
    public Integer getIsChief() { return isChief; }
    public void setIsChief(Integer isChief) { this.isChief = isChief; }
}
