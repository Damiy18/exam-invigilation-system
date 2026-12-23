package com.example.invigilation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.invigilation.common.BusinessException;
import com.example.invigilation.common.Validation;
import com.example.invigilation.dto.Dtos.ExamRowView;
import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.PageResult;
import com.example.invigilation.dto.Dtos.RoundDetailView;
import com.example.invigilation.dto.Dtos.RoundGenerateResult;
import com.example.invigilation.dto.Dtos.RoundView;
import com.example.invigilation.dto.Requests.RoundRequest;
import com.example.invigilation.entity.Exam;
import com.example.invigilation.entity.ExamRound;
import com.example.invigilation.mapper.ExamMapper;
import com.example.invigilation.mapper.ExamRoundMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class RoundService {
    private final ExamRoundMapper roundMapper;
    private final ExamMapper examMapper;
    private final ScheduleLockService lockService;
    private final ScheduleQueryService queryService;

    public RoundService(ExamRoundMapper roundMapper, ExamMapper examMapper,
                        ScheduleLockService lockService, ScheduleQueryService queryService) {
        this.roundMapper = roundMapper;
        this.examMapper = examMapper;
        this.lockService = lockService;
        this.queryService = queryService;
    }

    @Transactional(readOnly = true)
    public PageResult<RoundView> page(Integer page, Integer size, String name) {
        int p = Validation.page(page);
        int s = Validation.size(size);
        LambdaQueryWrapper<ExamRound> wrapper = new LambdaQueryWrapper<>();
        String keyword = Validation.trimToNull(name);
        if (keyword != null) {
            wrapper.like(ExamRound::getName, keyword);
        }
        wrapper.orderByDesc(ExamRound::getStartDate).orderByDesc(ExamRound::getId);
        Page<ExamRound> result = roundMapper.selectPage(new Page<>(p, s), wrapper);
        List<RoundView> views = result.getRecords().stream().map(this::toView).toList();
        return new PageResult<>(views, result.getTotal(), p, s);
    }

    @Transactional(readOnly = true)
    public List<RoundView> options() {
        return roundMapper.selectList(new LambdaQueryWrapper<ExamRound>()
                        .orderByDesc(ExamRound::getStartDate).orderByDesc(ExamRound::getId))
                .stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public RoundDetailView getDetail(Long id) {
        ExamRound round = requireRound(id);
        ScheduleSnapshot snapshot = queryService.loadSnapshot();
        List<ExamRowView> exams = queryService.buildAllRows(snapshot).stream()
                .filter(row -> Objects.equals(row.roundId(), id))
                .toList();
        RoundView view = toView(round, exams.size());
        return new RoundDetailView(view, exams);
    }

    @Transactional
    public RoundView create(RoundRequest request) {
        lockService.lock();
        ExamRound round = validateRound(request, new ExamRound());
        roundMapper.insert(round);
        return toView(round);
    }

    @Transactional
    public RoundView update(Long id, RoundRequest request) {
        lockService.lock();
        ExamRound round = requireRound(id);
        ExamRound before = copyOf(round);
        validateRound(request, round);

        boolean datesChanged = !Objects.equals(before.getStartDate(), round.getStartDate())
                || !Objects.equals(before.getEndDate(), round.getEndDate());
        if (datesChanged) {
            List<Exam> outside = examMapper.selectList(new QueryWrapper<Exam>()
                    .eq("round_id", id)
                    .isNotNull("exam_date")
                    .and(wrapper -> wrapper.lt("exam_date", round.getStartDate())
                            .or().gt("exam_date", round.getEndDate()))
                    .orderByAsc("id"));
            if (!outside.isEmpty()) {
                String examples = outside.stream().limit(3)
                        .map(exam -> "《" + (exam.getSubject() == null ? "待编辑场次" : exam.getSubject())
                                + "》" + exam.getExamDate())
                        .collect(Collectors.joining("、"));
                throw BusinessException.conflict("ROUND_DATE_CONFLICT",
                        "批次日期范围调整失败：已有 " + outside.size() + " 场关联考试超出新日期范围（"
                                + examples + (outside.size() > 3 ? " 等" : "") + "），请先调整考试场次",
                        null);
            }
        }
        roundMapper.updateById(round);
        return toView(round);
    }

    @Transactional
    public RoundGenerateResult generate(Long id) {
        lockService.lock();
        ExamRound round = requireRound(id);
        long existing = examMapper.selectCount(new QueryWrapper<Exam>().eq("round_id", id));
        if (existing > 0) {
            throw BusinessException.conflict("ROUND_ALREADY_GENERATED",
                    "该批次已生成 " + existing + " 场考试场次，不能重复生成", null);
        }
        int count = Validation.requirePositive(round.getExamCount(), "考试次数");
        for (int i = 0; i < count; i++) {
            Exam exam = new Exam();
            exam.setRoundId(id);
            examMapper.insert(exam);
        }
        return new RoundGenerateResult(count, "已生成 " + count + " 条待编辑考试场次，请逐条完善考试信息");
    }

    @Transactional
    public MessageResponse delete(Long id) {
        lockService.lock();
        ExamRound round = requireRound(id);
        long linked = examMapper.selectCount(new QueryWrapper<Exam>().eq("round_id", id));
        examMapper.update(null, new LambdaUpdateWrapper<Exam>()
                .eq(Exam::getRoundId, id)
                .set(Exam::getRoundId, null));
        roundMapper.deleteById(id);
        String message = linked > 0
                ? "批次“" + round.getName() + "”已删除，已保留 " + linked + " 场考试并解除批次关联"
                : "批次“" + round.getName() + "”已删除";
        return new MessageResponse(message);
    }

    private ExamRound validateRound(RoundRequest request, ExamRound target) {
        if (request == null) {
            throw BusinessException.badRequest("请求内容不能为空");
        }
        target.setName(Validation.requireText(request.name(), "批次名称", 100));
        if (request.startDate() == null) {
            throw BusinessException.badRequest("开始日期不能为空");
        }
        if (request.endDate() == null) {
            throw BusinessException.badRequest("结束日期不能为空");
        }
        if (request.startDate().isAfter(request.endDate())) {
            throw BusinessException.badRequest("开始日期不能晚于结束日期");
        }
        target.setStartDate(request.startDate());
        target.setEndDate(request.endDate());
        target.setExamCount(Validation.requirePositive(request.examCount(), "考试次数"));
        target.setRemark(Validation.optionalText(request.remark(), "备注", 500));
        return target;
    }

    private ExamRound copyOf(ExamRound round) {
        ExamRound copy = new ExamRound();
        copy.setId(round.getId());
        copy.setName(round.getName());
        copy.setStartDate(round.getStartDate());
        copy.setEndDate(round.getEndDate());
        copy.setExamCount(round.getExamCount());
        copy.setRemark(round.getRemark());
        return copy;
    }

    private ExamRound requireRound(Long id) {
        ExamRound round = id == null ? null : roundMapper.selectById(id);
        if (round == null) {
            throw BusinessException.notFound("考试批次不存在");
        }
        return round;
    }

    private RoundView toView(ExamRound round) {
        long generated = examMapper.selectCount(new QueryWrapper<Exam>().eq("round_id", round.getId()));
        return toView(round, generated);
    }

    private RoundView toView(ExamRound round, long generated) {
        return new RoundView(round.getId(), round.getName(), round.getStartDate(), round.getEndDate(),
                round.getExamCount(), round.getRemark(), generated);
    }
}
