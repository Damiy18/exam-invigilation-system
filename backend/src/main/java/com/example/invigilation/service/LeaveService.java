package com.example.invigilation.service;

import com.example.invigilation.common.BusinessException;
import com.example.invigilation.common.Validation;
import com.example.invigilation.dto.Dtos.LeaveImpact;
import com.example.invigilation.dto.Dtos.LeaveSaveResult;
import com.example.invigilation.dto.Dtos.LeaveView;
import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.PageResult;
import com.example.invigilation.dto.Requests.LeaveRequest;
import com.example.invigilation.entity.Teacher;
import com.example.invigilation.entity.TeacherLeave;
import com.example.invigilation.mapper.TeacherLeaveMapper;
import com.example.invigilation.mapper.TeacherMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service
public class LeaveService {
    private final TeacherLeaveMapper leaveMapper;
    private final TeacherMapper teacherMapper;
    private final ScheduleLockService lockService;
    private final ScheduleQueryService queryService;

    public LeaveService(TeacherLeaveMapper leaveMapper, TeacherMapper teacherMapper,
                        ScheduleLockService lockService, ScheduleQueryService queryService) {
        this.leaveMapper = leaveMapper;
        this.teacherMapper = teacherMapper;
        this.lockService = lockService;
        this.queryService = queryService;
    }

    @Transactional(readOnly = true)
    public PageResult<LeaveView> page(Integer page, Integer size, Long teacherId) {
        int p = Validation.page(page);
        int s = Validation.size(size);
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        List<TeacherLeave> filtered = snapshot.getLeaves().stream()
                .filter(leave -> teacherId == null || Objects.equals(teacherId, leave.getTeacherId()))
                .sorted(Comparator.comparing(TeacherLeave::getStartTime).reversed()
                        .thenComparing(TeacherLeave::getId, Comparator.reverseOrder()))
                .toList();
        List<LeaveView> views = filtered.stream()
                .skip((long) (p - 1) * s)
                .limit(s)
                .map(leave -> toView(leave, queryService.buildLeaveImpact(leave, snapshot), snapshot))
                .toList();
        return new PageResult<>(views, filtered.size(), p, s);
    }

    @Transactional(readOnly = true)
    public LeaveImpact previewImpact(Long teacherId, LocalDateTime startTime, LocalDateTime endTime) {
        validateTimeRange(startTime, endTime);
        requireTeacher(teacherId);
        TeacherLeave draft = new TeacherLeave();
        draft.setTeacherId(teacherId);
        draft.setStartTime(startTime);
        draft.setEndTime(endTime);
        return queryService.buildLeaveImpact(draft, queryService.loadSnapshot());
    }

    @Transactional(readOnly = true)
    public LeaveImpact getImpact(Long id) {
        TeacherLeave leave = requireLeave(id);
        return queryService.buildLeaveImpact(leave, queryService.loadSnapshot());
    }

    @Transactional
    public LeaveSaveResult create(LeaveRequest request) {
        lockService.lock();
        TeacherLeave leave = validateLeave(request, new TeacherLeave());
        leaveMapper.insert(leave);
        return afterMutation(leave, "请假已保存");
    }

    @Transactional
    public LeaveSaveResult update(Long id, LeaveRequest request) {
        lockService.lock();
        TeacherLeave leave = requireLeave(id);
        validateLeave(request, leave);
        leaveMapper.updateById(leave);
        return afterMutation(leave, "请假记录已更新");
    }

    @Transactional
    public MessageResponse delete(Long id) {
        lockService.lock();
        TeacherLeave leave = requireLeave(id);
        leaveMapper.deleteById(id);
        return new MessageResponse("请假记录已删除，相关考试异常状态已重新计算");
    }

    private LeaveSaveResult afterMutation(TeacherLeave leave, String action) {
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        LeaveImpact impact = queryService.buildLeaveImpact(leave, snapshot);
        LeaveView view = toView(leave, impact, snapshot);
        String message = buildMessage(action, impact);
        return new LeaveSaveResult(view, impact, message);
    }

    private String buildMessage(String action, LeaveImpact impact) {
        if (impact.affectedExamCount() == 0) {
            return action + "，当前未影响任何考试场次";
        }
        if (impact.conflictExamCount() > 0) {
            return action + "，影响 " + impact.affectedExamCount() + " 场考试，其中 "
                    + impact.conflictExamCount() + " 场已安排该教师，请前往监考安排调整";
        }
        return action + "，影响 " + impact.affectedExamCount() + " 场考试，其中暂无该教师的监考安排";
    }

    private LeaveView toView(TeacherLeave leave, LeaveImpact impact, ScheduleSnapshot snapshot) {
        Teacher teacher = snapshot.findTeacher(leave.getTeacherId());
        return new LeaveView(
                leave.getId(), leave.getTeacherId(),
                teacher == null ? "未知教师" : teacher.getName(),
                leave.getStartTime(), leave.getEndTime(), leave.getReason(),
                impact.affectedExamCount(), impact.conflictExamCount(),
                impact.conflictExamCount() > 0
        );
    }

    private TeacherLeave validateLeave(LeaveRequest request, TeacherLeave target) {
        if (request == null) {
            throw BusinessException.badRequest("请求内容不能为空");
        }
        if (request.teacherId() == null) {
            throw BusinessException.badRequest("必须选择教师");
        }
        requireTeacher(request.teacherId());
        validateTimeRange(request.startTime(), request.endTime());
        target.setTeacherId(request.teacherId());
        target.setStartTime(request.startTime());
        target.setEndTime(request.endTime());
        target.setReason(Validation.optionalText(request.reason(), "请假事由", 500));
        return target;
    }

    private void validateTimeRange(LocalDateTime startTime, LocalDateTime endTime) {
        if (startTime == null) {
            throw BusinessException.badRequest("请假开始时间不能为空");
        }
        if (endTime == null) {
            throw BusinessException.badRequest("请假结束时间不能为空");
        }
        if (!endTime.isAfter(startTime)) {
            throw BusinessException.badRequest("请假结束时间必须晚于开始时间");
        }
    }

    private Teacher requireTeacher(Long teacherId) {
        if (teacherId == null) {
            throw BusinessException.badRequest("必须选择教师");
        }
        Teacher teacher = teacherMapper.selectById(teacherId);
        if (teacher == null) {
            throw BusinessException.badRequest("所选教师不存在");
        }
        return teacher;
    }

    private TeacherLeave requireLeave(Long id) {
        TeacherLeave leave = id == null ? null : leaveMapper.selectById(id);
        if (leave == null) {
            throw BusinessException.notFound("请假记录不存在");
        }
        return leave;
    }
}
