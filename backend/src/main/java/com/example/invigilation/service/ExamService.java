package com.example.invigilation.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.invigilation.common.BusinessException;
import com.example.invigilation.common.Validation;
import com.example.invigilation.dto.Dtos.ExamRowView;
import com.example.invigilation.dto.Dtos.ExamUpdateViolation;
import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.PageResult;
import com.example.invigilation.dto.Dtos.Reason;
import com.example.invigilation.dto.Requests.ExamRequest;
import com.example.invigilation.entity.Classroom;
import com.example.invigilation.entity.Exam;
import com.example.invigilation.entity.ExamRound;
import com.example.invigilation.entity.Invigilator;
import com.example.invigilation.entity.Teacher;
import com.example.invigilation.mapper.ClassroomMapper;
import com.example.invigilation.mapper.ExamMapper;
import com.example.invigilation.mapper.ExamRoundMapper;
import com.example.invigilation.mapper.InvigilatorMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class ExamService {
    private final ExamMapper examMapper;
    private final ClassroomMapper classroomMapper;
    private final ExamRoundMapper roundMapper;
    private final InvigilatorMapper invigilatorMapper;
    private final ScheduleLockService lockService;
    private final ScheduleQueryService queryService;
    private final ScheduleEvaluator evaluator;

    public ExamService(ExamMapper examMapper, ClassroomMapper classroomMapper, ExamRoundMapper roundMapper,
                       InvigilatorMapper invigilatorMapper, ScheduleLockService lockService,
                       ScheduleQueryService queryService, ScheduleEvaluator evaluator) {
        this.examMapper = examMapper;
        this.classroomMapper = classroomMapper;
        this.roundMapper = roundMapper;
        this.invigilatorMapper = invigilatorMapper;
        this.lockService = lockService;
        this.queryService = queryService;
        this.evaluator = evaluator;
    }

    @Transactional(readOnly = true)
    public PageResult<ExamRowView> page(Integer page, Integer size, Long roundId,
                                        LocalDate examDate, String subject) {
        int p = Validation.page(page);
        int s = Validation.size(size);
        String keyword = Validation.trimToNull(subject);
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        List<ExamRowView> filtered = queryService.buildAllRows(snapshot).stream()
                .filter(row -> roundId == null || Objects.equals(roundId, row.roundId()))
                .filter(row -> examDate == null || Objects.equals(examDate, row.examDate()))
                .filter(row -> {
                    if (keyword == null) {
                        return true;
                    }
                    return row.subject() != null
                            && row.subject().toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT));
                })
                .toList();
        List<ExamRowView> records = filtered.stream()
                .skip((long) (p - 1) * s)
                .limit(s)
                .toList();
        return new PageResult<>(records, filtered.size(), p, s);
    }

    @Transactional(readOnly = true)
    public ExamRowView get(Long id) {
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        Exam exam = snapshot.findExam(id);
        if (exam == null) {
            throw BusinessException.notFound("考试场次不存在");
        }
        return queryService.buildRow(exam, snapshot);
    }

    @Transactional
    public ExamRowView create(ExamRequest request) {
        lockService.lock();
        Exam exam = validateExamRequest(request, new Exam());
        examMapper.insert(exam);
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        return queryService.buildRow(snapshot.findExam(exam.getId()), snapshot);
    }

    @Transactional
    public ExamRowView update(Long id, ExamRequest request) {
        lockService.lock();
        Exam existing = requireExam(id);
        Exam proposed = validateExamRequest(request, new Exam());
        proposed.setId(id);

        boolean scheduleChanged = !Objects.equals(existing.getExamDate(), proposed.getExamDate())
                || !Objects.equals(existing.getStartTime(), proposed.getStartTime())
                || !Objects.equals(existing.getEndTime(), proposed.getEndTime())
                || !Objects.equals(existing.getClassroomId(), proposed.getClassroomId())
                || !Objects.equals(existing.getRoundId(), proposed.getRoundId());

        if (scheduleChanged) {
            ScheduleSnapshot snapshot = queryService.loadSnapshot();
            List<ExamUpdateViolation> violations = new ArrayList<>();
            for (Invigilator assignment : snapshot.invigilatorsOfExam(id)) {
                List<Reason> reasons = evaluator.findBlockers(proposed, assignment.getTeacherId(), snapshot);
                if (!reasons.isEmpty()) {
                    Teacher teacher = snapshot.findTeacher(assignment.getTeacherId());
                    violations.add(new ExamUpdateViolation(
                            assignment.getTeacherId(),
                            teacher == null ? "未知教师" : teacher.getName(),
                            reasons));
                }
            }
            if (!violations.isEmpty()) {
                String detail = violations.stream()
                        .map(v -> v.teacherName() + "（" + v.reasons().stream()
                                .map(Reason::label).distinct().collect(Collectors.joining("、")) + "）")
                        .collect(Collectors.joining("、"));
                throw BusinessException.conflict("EXAM_UPDATE_CONFLICT",
                        "无法保存考试信息：" + detail + "不再符合安排条件，请先调整监考人员或恢复原来的考试信息",
                        violations);
            }
        }

        examMapper.updateById(proposed);
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        return queryService.buildRow(snapshot.findExam(id), snapshot);
    }

    @Transactional
    public MessageResponse delete(Long id) {
        lockService.lock();
        Exam exam = requireExam(id);
        long assignmentCount = invigilatorMapper.selectCount(
                new QueryWrapper<Invigilator>().eq("exam_id", id));
        invigilatorMapper.delete(new QueryWrapper<Invigilator>().eq("exam_id", id));
        examMapper.deleteById(id);
        String subject = evaluator.displaySubject(exam);
        String message = "考试场次“" + subject + "”已删除";
        if (assignmentCount > 0) {
            message += "，已级联删除 " + assignmentCount + " 条监考安排";
        }
        return new MessageResponse(message);
    }

    private Exam validateExamRequest(ExamRequest request, Exam target) {
        if (request == null) {
            throw BusinessException.badRequest("请求内容不能为空");
        }
        target.setSubject(Validation.requireText(request.subject(), "考试科目", 100));
        if (request.examDate() == null) {
            throw BusinessException.badRequest("考试日期不能为空");
        }
        if (request.startTime() == null) {
            throw BusinessException.badRequest("考试开始时间不能为空");
        }
        if (request.endTime() == null) {
            throw BusinessException.badRequest("考试结束时间不能为空");
        }
        if (!request.endTime().isAfter(request.startTime())) {
            throw BusinessException.badRequest("考试结束时间必须晚于开始时间");
        }
        if (request.classroomId() == null) {
            throw BusinessException.badRequest("必须选择考试教室");
        }
        Classroom classroom = classroomMapper.selectById(request.classroomId());
        if (classroom == null) {
            throw BusinessException.badRequest("所选考试教室不存在");
        }
        int needCount = request.needCount() == null ? classroom.getNeedCount() : request.needCount();
        Validation.requirePositive(needCount, "监考人数");

        if (request.roundId() != null) {
            ExamRound round = roundMapper.selectById(request.roundId());
            if (round == null) {
                throw BusinessException.badRequest("所属考试批次不存在");
            }
            if (request.examDate().isBefore(round.getStartDate())
                    || request.examDate().isAfter(round.getEndDate())) {
                throw BusinessException.badRequest(
                        "考试日期须在所属批次“" + round.getName() + "”的日期范围内（"
                                + round.getStartDate() + " 至 " + round.getEndDate() + "）");
            }
        }

        target.setExamDate(request.examDate());
        target.setStartTime(request.startTime());
        target.setEndTime(request.endTime());
        target.setClassroomId(request.classroomId());
        target.setClassName(Validation.optionalText(request.className(), "考试班级", 255));
        target.setNeedCount(needCount);
        target.setRoundId(request.roundId());
        return target;
    }

    private Exam requireExam(Long id) {
        Exam exam = id == null ? null : examMapper.selectById(id);
        if (exam == null) {
            throw BusinessException.notFound("考试场次不存在");
        }
        return exam;
    }
}
