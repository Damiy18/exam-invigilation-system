package com.example.invigilation.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.invigilation.common.BusinessException;
import com.example.invigilation.common.Validation;
import com.example.invigilation.dto.Dtos.ArrangementPage;
import com.example.invigilation.dto.Dtos.ArrangementSummary;
import com.example.invigilation.dto.Dtos.AutoArrangeResult;
import com.example.invigilation.dto.Dtos.ExamDetailView;
import com.example.invigilation.dto.Dtos.ExamRowView;
import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.Reason;
import com.example.invigilation.dto.ExamStatus;
import com.example.invigilation.entity.Exam;
import com.example.invigilation.entity.Invigilator;
import com.example.invigilation.entity.Teacher;
import com.example.invigilation.mapper.ExamMapper;
import com.example.invigilation.mapper.InvigilatorMapper;
import com.example.invigilation.mapper.TeacherMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ArrangementService {
    private final ExamMapper examMapper;
    private final TeacherMapper teacherMapper;
    private final InvigilatorMapper invigilatorMapper;
    private final ScheduleLockService lockService;
    private final ScheduleQueryService queryService;
    private final ScheduleEvaluator evaluator;
    private final ChiefService chiefService;

    public ArrangementService(ExamMapper examMapper, TeacherMapper teacherMapper,
                              InvigilatorMapper invigilatorMapper, ScheduleLockService lockService,
                              ScheduleQueryService queryService, ScheduleEvaluator evaluator,
                              ChiefService chiefService) {
        this.examMapper = examMapper;
        this.teacherMapper = teacherMapper;
        this.invigilatorMapper = invigilatorMapper;
        this.lockService = lockService;
        this.queryService = queryService;
        this.evaluator = evaluator;
        this.chiefService = chiefService;
    }

    @Transactional(readOnly = true)
    public ArrangementPage page(Integer page, Integer size, Long roundId, LocalDate examDate,
                                String subject, String status) {
        int p = Validation.page(page);
        int s = Validation.size(size);
        ExamStatus statusFilter = null;
        if (status != null && !status.isBlank()) {
            statusFilter = ExamStatus.parse(status);
            if (statusFilter == null) {
                throw BusinessException.badRequest("未知的安排状态");
            }
        }
        String keyword = Validation.trimToNull(subject);
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        List<ExamRowView> allRows = queryService.buildAllRows(snapshot);
        ArrangementSummary summary = queryService.summarize(allRows);

        ExamStatus finalStatusFilter = statusFilter;
        List<ExamRowView> filtered = allRows.stream()
                .filter(row -> roundId == null || Objects.equals(roundId, row.roundId()))
                .filter(row -> examDate == null || Objects.equals(examDate, row.examDate()))
                .filter(row -> keyword == null || (row.subject() != null
                        && row.subject().toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT))))
                .filter(row -> finalStatusFilter == null || row.status() == finalStatusFilter)
                .toList();
        List<ExamRowView> records = filtered.stream()
                .skip((long) (p - 1) * s)
                .limit(s)
                .toList();
        return new ArrangementPage(records, filtered.size(), p, s, summary);
    }

    @Transactional(readOnly = true)
    public ExamDetailView detail(Long examId) {
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        Exam exam = snapshot.findExam(examId);
        if (exam == null) {
            throw BusinessException.notFound("考试场次不存在");
        }
        return queryService.buildDetail(exam, snapshot);
    }

    @Transactional(rollbackFor = Exception.class)
    public AutoArrangeResult autoArrange(Long examId) {
        lockService.lock();
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        Exam exam = snapshot.findExam(examId);
        if (exam == null) {
            throw BusinessException.notFound("考试场次不存在");
        }

        List<Invigilator> existing = snapshot.invigilatorsOfExam(examId);
        int assigned = existing.size();
        if (!evaluator.isComplete(exam, snapshot)) {
            return failedAuto("INCOMPLETE_EXAM", "考试信息尚未完善，无法自动排考",
                    assigned, exam.getNeedCount() == null ? 0 : exam.getNeedCount(), 0, 0, 0, 0);
        }
        int need = exam.getNeedCount();
        if (assigned >= need) {
            String message = assigned > need ? "本场已排满（当前超额安排），无需自动排考" : "本场已排满，无需自动排考";
            return new AutoArrangeResult(false, "ALREADY_FULL", message,
                    assigned, need, 0, 0, 0, 0, 0, List.of());
        }

        Set<Long> assignedTeacherIds = existing.stream()
                .map(Invigilator::getTeacherId)
                .collect(Collectors.toCollection(HashSet::new));
        List<Teacher> candidates = snapshot.getTeachers().stream()
                .filter(teacher -> !assignedTeacherIds.contains(teacher.getId()))
                .filter(teacher -> evaluator.findBlockers(exam, teacher.getId(), snapshot).isEmpty())
                .sorted(Comparator
                        .comparingLong((Teacher teacher) -> participationCount(teacher, exam, snapshot))
                        .thenComparing(Teacher::getId))
                .toList();

        int lack = need - assigned;
        if (candidates.size() < lack) {
            int shortage = lack - candidates.size();
            return new AutoArrangeResult(false, "INSUFFICIENT_TEACHERS",
                    "可用教师不足，还差" + shortage + "人",
                    assigned, need, lack, 0, candidates.size(), lack, shortage, List.of());
        }

        List<Teacher> selected = candidates.stream().limit(lack).toList();
        boolean hasChief = existing.stream().anyMatch(inv -> Objects.equals(inv.getIsChief(), 1));
        boolean newChiefAssigned = false;
        for (int i = 0; i < selected.size(); i++) {
            Teacher teacher = selected.get(i);
            Invigilator invigilator = new Invigilator();
            invigilator.setExamId(examId);
            invigilator.setTeacherId(teacher.getId());
            boolean chief = !hasChief && i == 0;
            if (chief) {
                newChiefAssigned = true;
            }
            invigilator.setIsChief(chief ? 1 : 0);
            invigilatorMapper.insert(invigilator);
        }
        int after = assigned + lack;
        String message = "自动排考成功，已补充 " + lack + " 名监考教师";
        if (newChiefAssigned) {
            message += "，并确定主考";
        }
        return new AutoArrangeResult(true, "SUCCESS", message,
                after, need, 0, lack, candidates.size(), lack, 0,
                selected.stream().map(Teacher::getName).toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public MessageResponse addInvigilator(Long examId, Long teacherId) {
        lockService.lock();
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        Exam exam = snapshot.findExam(examId);
        if (exam == null) {
            throw BusinessException.notFound("考试场次不存在");
        }
        if (teacherId == null) {
            throw BusinessException.badRequest("必须选择教师");
        }
        Teacher teacher = snapshot.findTeacher(teacherId);
        if (teacher == null) {
            throw BusinessException.notFound("教师不存在");
        }
        if (!evaluator.isComplete(exam, snapshot)) {
            throw BusinessException.badRequest("考试信息尚未完善，无法添加监考人员");
        }
        List<Invigilator> existing = snapshot.invigilatorsOfExam(examId);
        if (existing.stream().anyMatch(inv -> Objects.equals(inv.getTeacherId(), teacherId))) {
            throw BusinessException.conflict("ALREADY_ASSIGNED",
                    "教师“" + teacher.getName() + "”已在本场考试中，不能重复安排", null);
        }
        int need = exam.getNeedCount();
        if (existing.size() >= need) {
            String message = existing.size() > need
                    ? "本场已超额安排，不能继续添加监考人员"
                    : "本场已排满，不能继续添加监考人员";
            throw BusinessException.conflict("EXAM_FULL", message, null);
        }
        List<Reason> blockers = evaluator.findBlockers(exam, teacherId, snapshot);
        if (!blockers.isEmpty()) {
            String detail = blockers.stream()
                    .map(reason -> reason.label() + "：" + reason.detail())
                    .collect(Collectors.joining("；"));
            throw BusinessException.conflict("INVIGILATOR_CONSTRAINT_VIOLATION",
                    "无法添加教师“" + teacher.getName() + "”：" + detail, blockers);
        }

        boolean hasChief = existing.stream().anyMatch(inv -> Objects.equals(inv.getIsChief(), 1));
        Invigilator invigilator = new Invigilator();
        invigilator.setExamId(examId);
        invigilator.setTeacherId(teacherId);
        invigilator.setIsChief(hasChief ? 0 : 1);
        invigilatorMapper.insert(invigilator);
        return new MessageResponse("已添加监考教师“" + teacher.getName() + "”"
                + (hasChief ? "" : "，并设为主考"));
    }

    @Transactional(rollbackFor = Exception.class)
    public MessageResponse removeInvigilator(Long examId, Long invigilatorId) {
        lockService.lock();
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        if (snapshot.findExam(examId) == null) {
            throw BusinessException.notFound("考试场次不存在");
        }
        Invigilator assignment = invigilatorMapper.selectById(invigilatorId);
        if (assignment == null || !Objects.equals(assignment.getExamId(), examId)) {
            throw BusinessException.notFound("监考安排不存在");
        }
        Teacher teacher = snapshot.findTeacher(assignment.getTeacherId());
        int remaining = snapshot.invigilatorsOfExam(examId).size() - 1;
        boolean wasChief = Objects.equals(assignment.getIsChief(), 1);
        invigilatorMapper.deleteById(invigilatorId);
        chiefService.normalizeChief(examId);
        String message = "已删除监考教师“" + (teacher == null ? "未知教师" : teacher.getName()) + "”";
        if (wasChief && remaining > 0) {
            message += "，主考已自动递补";
        }
        return new MessageResponse(message);
    }

    @Transactional(rollbackFor = Exception.class)
    public MessageResponse clear(Long examId) {
        lockService.lock();
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        if (snapshot.findExam(examId) == null) {
            throw BusinessException.notFound("考试场次不存在");
        }
        int count = snapshot.invigilatorsOfExam(examId).size();
        if (count == 0) {
            return new MessageResponse("本场暂无监考安排");
        }
        invigilatorMapper.delete(new QueryWrapper<Invigilator>().eq("exam_id", examId));
        return new MessageResponse("已清空本场 " + count + " 条监考安排");
    }

    private long participationCount(Teacher teacher, Exam target, ScheduleSnapshot snapshot) {
        return snapshot.invigilatorsOfTeacher(teacher.getId()).stream()
                .filter(inv -> {
                    if (target.getRoundId() == null) {
                        return true;
                    }
                    Exam other = snapshot.findExam(inv.getExamId());
                    return other != null && Objects.equals(other.getRoundId(), target.getRoundId());
                })
                .count();
    }

    private AutoArrangeResult failedAuto(String code, String message, int assigned, int need,
                                         int missing, int available, int required, int shortage) {
        return new AutoArrangeResult(false, code, message, assigned, need, missing,
                0, available, required, shortage, List.of());
    }
}
