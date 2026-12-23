package com.example.invigilation.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.invigilation.entity.Classroom;
import com.example.invigilation.entity.Exam;
import com.example.invigilation.entity.ExamRound;
import com.example.invigilation.entity.Teacher;
import com.example.invigilation.entity.TeacherLeave;
import com.example.invigilation.mapper.ClassroomMapper;
import com.example.invigilation.mapper.ExamMapper;
import com.example.invigilation.mapper.ExamRoundMapper;
import com.example.invigilation.mapper.TeacherLeaveMapper;
import com.example.invigilation.mapper.TeacherMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 首次启动（空库）时写入演示数据：20 名教师、学校场地表中的 652 间教室、
 * 1 个批次、2 场考试、2 条请假记录；初始不预置监考安排。
 */
@Component
public class DataInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final TeacherMapper teacherMapper;
    private final ClassroomMapper classroomMapper;
    private final ExamRoundMapper roundMapper;
    private final ExamMapper examMapper;
    private final TeacherLeaveMapper leaveMapper;
    private final ObjectMapper objectMapper;

    public DataInitializer(TeacherMapper teacherMapper, ClassroomMapper classroomMapper,
                           ExamRoundMapper roundMapper, ExamMapper examMapper,
                           TeacherLeaveMapper leaveMapper, ObjectMapper objectMapper) {
        this.teacherMapper = teacherMapper;
        this.classroomMapper = classroomMapper;
        this.roundMapper = roundMapper;
        this.examMapper = examMapper;
        this.leaveMapper = leaveMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (teacherMapper.selectCount(null) > 0) {
            return;
        }

        List<Teacher> teachers = List.of(
                teacher("张伟", "计算机学院", "教授", "13800000001"),
                teacher("王芳", "外国语学院", "副教授", "13800000002"),
                teacher("李强", "数学学院", "讲师", "13800000003"),
                teacher("刘洋", "物理学院", "副教授", "13800000004"),
                teacher("陈静", "经济管理学院", "讲师", "13800000005"),
                teacher("杨帆", "计算机学院", "讲师", "13800000006"),
                teacher("赵敏", "外国语学院", "教授", "13800000007"),
                teacher("黄磊", "数学学院", "副教授", "13800000008"),
                teacher("周婷", "物理学院", "讲师", "13800000009"),
                teacher("吴涛", "计算机学院", "副教授", "13800000010"),
                teacher("徐丽", "经济管理学院", "讲师", "13800000011"),
                teacher("孙浩", "马克思主义学院", "讲师", "13800000012"),
                teacher("马超", "数学学院", "助教", "13800000013"),
                teacher("朱琳", "外国语学院", "讲师", "13800000014"),
                teacher("胡军", "物理学院", "教授", "13800000015"),
                teacher("郭燕", "计算机学院", "讲师", "13800000016"),
                teacher("何平", "经济管理学院", "副教授", "13800000017"),
                teacher("高翔", "体育学院", "讲师", "13800000018"),
                teacher("林雪", "马克思主义学院", "副教授", "13800000019"),
                teacher("罗成", "艺术学院", "助教", "13800000020")
        );
        teachers.forEach(teacherMapper::insert);

        List<ClassroomSeed> classroomSeeds = loadClassroomSeeds();
        Map<String, Classroom> classroomByCode = new HashMap<>();
        for (ClassroomSeed seed : classroomSeeds) {
            Classroom classroom = new Classroom();
            classroom.setCode(seed.code());
            classroom.setName(seed.name());
            classroom.setCampus(seed.campus());
            classroom.setRoomType(seed.roomType());
            classroom.setBuilding(seed.building());
            classroom.setFloorNo(seed.floorNo());
            classroom.setCapacity(seed.capacity());
            classroom.setSeatCount(seed.seatCount());
            classroom.setExamSeatCount(seed.examSeatCount());
            classroom.setNeedCount(seed.needCount() == null ? 2 : seed.needCount());
            classroom.setBorrowable(seed.borrowable());
            classroom.setSchedulable(seed.schedulable());
            classroom.setUsingDepartment(seed.usingDepartment());
            classroom.setOwnerDepartment(seed.ownerDepartment());
            classroom.setSecondaryType(seed.secondaryType());
            classroom.setRemark(seed.remark());
            classroomMapper.insert(classroom);
            classroomByCode.put(classroom.getCode(), classroom);
        }
        Classroom room1206 = classroomByCode.get("00222");
        Classroom room1101 = classroomByCode.get("00007");
        if (room1206 == null || room1101 == null) {
            throw new IllegalStateException("教室初始化数据缺少 1206 或 1101 场地");
        }

        ExamRound round = new ExamRound();
        round.setName("12月英语四六级考试");
        round.setStartDate(LocalDate.of(2026, 12, 12));
        round.setEndDate(LocalDate.of(2026, 12, 12));
        round.setExamCount(2);
        round.setRemark("全国大学英语四、六级考试（课程设计演示批次）");
        roundMapper.insert(round);

        examMapper.insert(exam("大学英语四级", LocalDate.of(2026, 12, 12),
                LocalTime.of(9, 0), LocalTime.of(11, 0), room1206.getId(),
                "2024级大学英语四级（校本部）", 2, round.getId()));
        examMapper.insert(exam("大学英语六级", LocalDate.of(2026, 12, 12),
                LocalTime.of(15, 0), LocalTime.of(17, 0), room1101.getId(),
                "2024级大学英语六级（校本部）", 2, round.getId()));

        leaveMapper.insert(leave(teachers.get(0).getId(),
                LocalDateTime.of(2026, 12, 12, 8, 30),
                LocalDateTime.of(2026, 12, 12, 10, 0), "参加学校教学研讨会"));
        leaveMapper.insert(leave(teachers.get(1).getId(),
                LocalDateTime.of(2026, 12, 12, 14, 0),
                LocalDateTime.of(2026, 12, 12, 18, 0), "因病请假"));

        log.info("演示数据初始化完成：20 名教师、{} 间教室、1 个考试批次、2 场考试、2 条请假记录",
                classroomSeeds.size());
    }

    private Teacher teacher(String name, String dept, String title, String phone) {
        Teacher teacher = new Teacher();
        teacher.setName(name);
        teacher.setDept(dept);
        teacher.setTitle(title);
        teacher.setPhone(phone);
        return teacher;
    }

    private List<ClassroomSeed> loadClassroomSeeds() {
        try (InputStream input = new ClassPathResource("db/classrooms-school.json").getInputStream()) {
            return objectMapper.readValue(input, new TypeReference<List<ClassroomSeed>>() {
            });
        } catch (IOException ex) {
            throw new IllegalStateException("读取学校教室初始化数据失败", ex);
        }
    }

    private Exam exam(String subject, LocalDate date, LocalTime start, LocalTime end,
                      Long classroomId, String className, int needCount, Long roundId) {
        Exam exam = new Exam();
        exam.setSubject(subject);
        exam.setExamDate(date);
        exam.setStartTime(start);
        exam.setEndTime(end);
        exam.setClassroomId(classroomId);
        exam.setClassName(className);
        exam.setNeedCount(needCount);
        exam.setRoundId(roundId);
        return exam;
    }

    private TeacherLeave leave(Long teacherId, LocalDateTime start, LocalDateTime end, String reason) {
        TeacherLeave leave = new TeacherLeave();
        leave.setTeacherId(teacherId);
        leave.setStartTime(start);
        leave.setEndTime(end);
        leave.setReason(reason);
        return leave;
    }

    private record ClassroomSeed(
            String code,
            String name,
            String campus,
            String roomType,
            String building,
            String floorNo,
            Integer capacity,
            Integer seatCount,
            Integer examSeatCount,
            Integer needCount,
            Boolean borrowable,
            Boolean schedulable,
            String usingDepartment,
            String ownerDepartment,
            String secondaryType,
            String remark
    ) {
    }
}
