package com.example.invigilation.service;

import com.example.invigilation.mapper.TeacherMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 排考相关写操作的串行化锁。
 * <p>
 * 所有可能改变“哪些教师仍符合条件”的写操作（教师/教室/批次/考试/请假/监考安排）都在事务中
 * 先对 teacher 表加写锁。这样自动排考读取候选教师、请假和既有监考关系时不会与并发写入交错，
 * 同时避免直接引入额外的锁表或缓存。
 */
@Service
public class ScheduleLockService {
    private final TeacherMapper teacherMapper;

    public ScheduleLockService(TeacherMapper teacherMapper) {
        this.teacherMapper = teacherMapper;
    }

    public void lock() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("排考写操作必须在事务中执行");
        }
        teacherMapper.lockAll();
    }
}
