package com.example.invigilation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.invigilation.common.BusinessException;
import com.example.invigilation.common.Validation;
import com.example.invigilation.dto.Dtos.ClassroomView;
import com.example.invigilation.dto.Dtos.MessageResponse;
import com.example.invigilation.dto.Dtos.PageResult;
import com.example.invigilation.dto.Requests.ClassroomRequest;
import com.example.invigilation.entity.Classroom;
import com.example.invigilation.entity.Exam;
import com.example.invigilation.mapper.ClassroomMapper;
import com.example.invigilation.mapper.ExamMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class ClassroomService {
    private final ClassroomMapper classroomMapper;
    private final ExamMapper examMapper;
    private final ScheduleLockService lockService;

    public ClassroomService(ClassroomMapper classroomMapper, ExamMapper examMapper,
                            ScheduleLockService lockService) {
        this.classroomMapper = classroomMapper;
        this.examMapper = examMapper;
        this.lockService = lockService;
    }

    @Transactional(readOnly = true)
    public PageResult<ClassroomView> page(Integer page, Integer size, String name, String keyword,
                                          String campus, String roomType, String building,
                                          Boolean borrowable, Boolean schedulable) {
        int p = Validation.page(page);
        int s = Validation.size(size);
        LambdaQueryWrapper<Classroom> wrapper = new LambdaQueryWrapper<>();
        String exactName = Validation.trimToNull(name);
        String anyKeyword = Validation.trimToNull(keyword);
        String campusFilter = Validation.trimToNull(campus);
        String roomTypeFilter = Validation.trimToNull(roomType);
        String buildingFilter = Validation.trimToNull(building);
        if (anyKeyword != null) {
            wrapper.and(w -> w.like(Classroom::getName, anyKeyword)
                    .or().like(Classroom::getCode, anyKeyword)
                    .or().like(Classroom::getBuilding, anyKeyword)
                    .or().like(Classroom::getUsingDepartment, anyKeyword));
        }
        if (exactName != null) {
            wrapper.like(Classroom::getName, exactName);
        }
        if (campusFilter != null) {
            wrapper.eq(Classroom::getCampus, campusFilter);
        }
        if (roomTypeFilter != null) {
            wrapper.eq(Classroom::getRoomType, roomTypeFilter);
        }
        if (buildingFilter != null) {
            wrapper.eq(Classroom::getBuilding, buildingFilter);
        }
        if (borrowable != null) {
            wrapper.eq(Classroom::getBorrowable, borrowable);
        }
        if (schedulable != null) {
            wrapper.eq(Classroom::getSchedulable, schedulable);
        }
        wrapper.orderByAsc(Classroom::getId);
        Page<Classroom> result = classroomMapper.selectPage(new Page<>(p, s), wrapper);
        List<ClassroomView> views = result.getRecords().stream().map(this::toView).toList();
        return new PageResult<>(views, result.getTotal(), p, s);
    }

    @Transactional(readOnly = true)
    public List<ClassroomView> options() {
        List<Classroom> classrooms = classroomMapper.selectList(
                new LambdaQueryWrapper<Classroom>().orderByAsc(Classroom::getId));
        Map<Long, Long> referenceCounts = examMapper.selectList(null).stream()
                .map(Exam::getClassroomId)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(id -> id, Collectors.counting()));
        return classrooms.stream()
                .map(classroom -> toView(classroom, referenceCounts.getOrDefault(classroom.getId(), 0L)))
                .toList();
    }

    @Transactional
    public ClassroomView create(ClassroomRequest request) {
        lockService.lock();
        Classroom classroom = validateClassroom(request, new Classroom());
        classroomMapper.insert(classroom);
        return toView(classroom);
    }

    @Transactional
    public ClassroomView update(Long id, ClassroomRequest request) {
        lockService.lock();
        Classroom classroom = requireClassroom(id);
        validateClassroom(request, classroom);
        classroomMapper.updateById(classroom);
        return toView(classroom);
    }

    @Transactional
    public MessageResponse delete(Long id) {
        lockService.lock();
        Classroom classroom = requireClassroom(id);
        long references = examMapper.selectCount(new QueryWrapper<Exam>().eq("classroom_id", id));
        if (references > 0) {
            throw BusinessException.conflict("CLASSROOM_IN_USE",
                    "教室“" + classroom.getName() + "”已被 " + references + " 场考试引用，不允许删除",
                    null);
        }
        classroomMapper.deleteById(id);
        return new MessageResponse("教室“" + classroom.getName() + "”已删除");
    }

    private Classroom validateClassroom(ClassroomRequest request, Classroom target) {
        if (request == null) {
            throw BusinessException.badRequest("请求内容不能为空");
        }
        target.setName(Validation.requireText(request.name(), "教室名称", 100));
        target.setCapacity(Validation.requirePositive(request.capacity(), "教室容量"));
        target.setNeedCount(Validation.requirePositive(request.needCount(), "默认监考人数"));
        return target;
    }

    private Classroom requireClassroom(Long id) {
        Classroom classroom = id == null ? null : classroomMapper.selectById(id);
        if (classroom == null) {
            throw BusinessException.notFound("教室不存在");
        }
        return classroom;
    }

    private ClassroomView toView(Classroom classroom) {
        long count = examMapper.selectCount(new QueryWrapper<Exam>().eq("classroom_id", classroom.getId()));
        return toView(classroom, count);
    }

    private ClassroomView toView(Classroom classroom, long count) {
        return new ClassroomView(
                classroom.getId(), classroom.getCode(), classroom.getName(), classroom.getCampus(),
                classroom.getRoomType(), classroom.getBuilding(), classroom.getFloorNo(),
                classroom.getCapacity(), classroom.getSeatCount(), classroom.getExamSeatCount(),
                classroom.getNeedCount(), classroom.getBorrowable(), classroom.getSchedulable(),
                classroom.getUsingDepartment(), classroom.getOwnerDepartment(),
                classroom.getSecondaryType(), classroom.getRemark(), count);
    }
}
