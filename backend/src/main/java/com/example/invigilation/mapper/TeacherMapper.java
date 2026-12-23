package com.example.invigilation.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.invigilation.entity.Teacher;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface TeacherMapper extends BaseMapper<Teacher> {

    /**
     * 所有会改变可用教师/排考结果的写操作先锁住教师集合，保证并发下约束校验与写入的串行化。
     */
    @Select("SELECT * FROM teacher ORDER BY id FOR UPDATE")
    List<Teacher> lockAll();
}
