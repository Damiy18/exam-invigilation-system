package com.example.invigilation.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.invigilation.entity.Invigilator;
import com.example.invigilation.mapper.InvigilatorMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * 保证一场考试最多一名主考；没有主考时由排在最前（安排记录 id 最小）的教师递补。
 */
@Service
public class ChiefService {
    private final InvigilatorMapper invigilatorMapper;

    public ChiefService(InvigilatorMapper invigilatorMapper) {
        this.invigilatorMapper = invigilatorMapper;
    }

    public void normalizeChief(Long examId) {
        List<Invigilator> assignments = invigilatorMapper.selectList(
                new QueryWrapper<Invigilator>().eq("exam_id", examId).orderByAsc("id"));
        if (assignments.isEmpty()) {
            return;
        }
        Invigilator desired = assignments.stream()
                .filter(inv -> Objects.equals(inv.getIsChief(), 1))
                .findFirst()
                .orElse(assignments.get(0));
        for (Invigilator assignment : assignments) {
            int wanted = Objects.equals(assignment.getId(), desired.getId()) ? 1 : 0;
            if (!Objects.equals(assignment.getIsChief(), wanted)) {
                assignment.setIsChief(wanted);
                invigilatorMapper.updateById(assignment);
            }
        }
    }
}
