package com.example.invigilation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.invigilation.common.BusinessException;
import com.example.invigilation.common.Validation;
import com.example.invigilation.dto.Dtos.ExamInfo;
import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.PageResult;
import com.example.invigilation.dto.Dtos.TeacherDeleteImpact;
import com.example.invigilation.dto.Dtos.TeacherView;
import com.example.invigilation.dto.Requests.TeacherRequest;
import com.example.invigilation.entity.Invigilator;
import com.example.invigilation.entity.Teacher;
import com.example.invigilation.entity.TeacherLeave;
import com.example.invigilation.mapper.InvigilatorMapper;
import com.example.invigilation.mapper.TeacherLeaveMapper;
import com.example.invigilation.mapper.TeacherMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class TeacherService {
    private final TeacherMapper teacherMapper;
    private final InvigilatorMapper invigilatorMapper;
    private final TeacherLeaveMapper leaveMapper;
    private final ScheduleQueryService queryService;
    private final ScheduleLockService lockService;
    private final ChiefService chiefService;

    public TeacherService(TeacherMapper teacherMapper, InvigilatorMapper invigilatorMapper,
                          TeacherLeaveMapper leaveMapper, ScheduleQueryService queryService,
                          ScheduleLockService lockService, ChiefService chiefService) {
        this.teacherMapper = teacherMapper;
        this.invigilatorMapper = invigilatorMapper;
        this.leaveMapper = leaveMapper;
        this.queryService = queryService;
        this.lockService = lockService;
        this.chiefService = chiefService;
    }

    @Transactional(readOnly = true)
    public PageResult<TeacherView> page(Integer page, Integer size, String name, String dept) {
        int p = Validation.page(page);
        int s = Validation.size(size);
        LambdaQueryWrapper<Teacher> wrapper = new LambdaQueryWrapper<>();
        String nameKeyword = Validation.trimToNull(name);
        String deptKeyword = Validation.trimToNull(dept);
        if (nameKeyword != null) {
            wrapper.like(Teacher::getName, nameKeyword);
        }
        if (deptKeyword != null) {
            wrapper.like(Teacher::getDept, deptKeyword);
        }
        wrapper.orderByAsc(Teacher::getId);
        Page<Teacher> result = teacherMapper.selectPage(new Page<>(p, s), wrapper);
        List<TeacherView> views = result.getRecords().stream().map(this::toView).toList();
        return new PageResult<>(views, result.getTotal(), p, s);
    }

    @Transactional(readOnly = true)
    public List<TeacherView> options() {
        return teacherMapper.selectList(new LambdaQueryWrapper<Teacher>().orderByAsc(Teacher::getId))
                .stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public TeacherView get(Long id) {
        return toView(requireTeacher(id));
    }

    @Transactional
    public TeacherView create(TeacherRequest request) {
        lockService.lock();
        Teacher teacher = validateTeacher(request, new Teacher());
        teacherMapper.insert(teacher);
        return toView(teacher);
    }

    @Transactional
    public TeacherView update(Long id, TeacherRequest request) {
        lockService.lock();
        Teacher teacher = requireTeacher(id);
        validateTeacher(request, teacher);
        teacherMapper.updateById(teacher);
        return toView(teacher);
    }

    @Transactional(readOnly = true)
    public TeacherDeleteImpact deleteImpact(Long id) {
        Teacher teacher = requireTeacher(id);
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        List<Invigilator> assignments = snapshot.invigilatorsOfTeacher(teacher.getId());
        Set<Long> affectedExamIds = assignments.stream()
                .map(Invigilator::getExamId)
                .collect(Collectors.toSet());
        List<ExamInfo> affectedExams = snapshot.getExams().stream()
                .filter(exam -> affectedExamIds.contains(exam.getId()))
                .sorted(Comparator.comparing(exam -> exam.getId()))
                .map(exam -> queryService.toExamInfo(exam, snapshot))
                .toList();
        int chiefReplacementCount = (int) assignments.stream()
                .filter(inv -> Objects.equals(inv.getIsChief(), 1))
                .map(Invigilator::getExamId)
                .distinct()
                .count();
        return new TeacherDeleteImpact(
                assignments.size(),
                snapshot.leavesOfTeacher(teacher.getId()).size(),
                affectedExamIds.size(),
                chiefReplacementCount,
                affectedExams
        );
    }

    @Transactional
    public MessageResponse delete(Long id, boolean confirmAssignments) {
        lockService.lock();
        Teacher teacher = requireTeacher(id);
        List<Invigilator> assignments = invigilatorMapper.selectList(
                new QueryWrapper<Invigilator>().eq("teacher_id", id));
        if (!assignments.isEmpty() && !confirmAssignments) {
            Long examCount = assignments.stream().map(Invigilator::getExamId).distinct().count();
            throw BusinessException.conflict(
                    "TEACHER_HAS_ASSIGNMENTS",
                    "该教师存在 " + assignments.size() + " 条监考安排，涉及 " + examCount
                            + " 场考试。请先确认删除影响，确认后将连带清理监考记录和请假记录。",
                    null);
        }

        List<Long> affectedExamIds = assignments.stream()
                .map(Invigilator::getExamId).distinct().toList();
        int leaveCount = Math.toIntExact(leaveMapper.selectCount(
                new QueryWrapper<TeacherLeave>().eq("teacher_id", id)));

        if (!assignments.isEmpty()) {
            invigilatorMapper.delete(new QueryWrapper<Invigilator>().eq("teacher_id", id));
            for (Long examId : affectedExamIds) {
                chiefService.normalizeChief(examId);
            }
        }
        leaveMapper.delete(new QueryWrapper<TeacherLeave>().eq("teacher_id", id));
        teacherMapper.deleteById(id);

        String message = "教师“" + teacher.getName() + "”已删除，清理监考安排 "
                + assignments.size() + " 条、请假记录 " + leaveCount + " 条";
        if (!affectedExamIds.isEmpty()) {
            message += "，涉及 " + affectedExamIds.size() + " 场考试的主考信息已重新计算";
        }
        return new MessageResponse(message);
    }

    private Teacher validateTeacher(TeacherRequest request, Teacher target) {
        if (request == null) {
            throw BusinessException.badRequest("请求内容不能为空");
        }
        target.setName(Validation.requireText(request.name(), "教师姓名", 50));
        target.setDept(Validation.optionalText(request.dept(), "所属院系", 100));
        target.setPhone(Validation.optionalText(request.phone(), "联系电话", 30));
        target.setTitle(Validation.optionalText(request.title(), "职称", 50));
        return target;
    }

    private Teacher requireTeacher(Long id) {
        Teacher teacher = id == null ? null : teacherMapper.selectById(id);
        if (teacher == null) {
            throw BusinessException.notFound("教师不存在");
        }
        return teacher;
    }

    private TeacherView toView(Teacher teacher) {
        int assignments = Math.toIntExact(invigilatorMapper.selectCount(
                new QueryWrapper<Invigilator>().eq("teacher_id", teacher.getId())));
        int leaves = Math.toIntExact(leaveMapper.selectCount(
                new QueryWrapper<TeacherLeave>().eq("teacher_id", teacher.getId())));
        return new TeacherView(teacher.getId(), teacher.getName(), teacher.getDept(), teacher.getPhone(),
                teacher.getTitle(), assignments, leaves);
    }
}
