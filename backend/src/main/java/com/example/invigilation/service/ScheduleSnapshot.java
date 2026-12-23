package com.example.invigilation.service;

import com.example.invigilation.entity.Classroom;
import com.example.invigilation.entity.Exam;
import com.example.invigilation.entity.ExamRound;
import com.example.invigilation.entity.Invigilator;
import com.example.invigilation.entity.Teacher;
import com.example.invigilation.entity.TeacherLeave;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 一次排考判断所用的只读数据快照。所有冲突判断都在内存中进行，
 * 避免逐场考试、逐名教师访问数据库造成 N+1 查询。
 */
public final class ScheduleSnapshot {
    private final List<Exam> exams;
    private final List<Invigilator> invigilators;
    private final List<Teacher> teachers;
    private final List<TeacherLeave> leaves;
    private final List<Classroom> classrooms;
    private final List<ExamRound> rounds;

    private final Map<Long, Exam> examById = new HashMap<>();
    private final Map<Long, Teacher> teacherById = new HashMap<>();
    private final Map<Long, Classroom> classroomById = new HashMap<>();
    private final Map<Long, ExamRound> roundById = new HashMap<>();
    private final Map<Long, List<Invigilator>> invigilatorsByExam = new HashMap<>();
    private final Map<Long, List<Invigilator>> invigilatorsByTeacher = new HashMap<>();
    private final Map<Long, List<TeacherLeave>> leavesByTeacher = new HashMap<>();

    private ScheduleSnapshot(List<Exam> exams, List<Invigilator> invigilators, List<Teacher> teachers,
                             List<TeacherLeave> leaves, List<Classroom> classrooms, List<ExamRound> rounds) {
        this.exams = List.copyOf(exams);
        this.invigilators = List.copyOf(invigilators);
        this.teachers = List.copyOf(teachers);
        this.leaves = List.copyOf(leaves);
        this.classrooms = List.copyOf(classrooms);
        this.rounds = List.copyOf(rounds);

        for (Exam exam : this.exams) {
            examById.put(exam.getId(), exam);
        }
        for (Teacher teacher : this.teachers) {
            teacherById.put(teacher.getId(), teacher);
        }
        for (Classroom classroom : this.classrooms) {
            classroomById.put(classroom.getId(), classroom);
        }
        for (ExamRound round : this.rounds) {
            roundById.put(round.getId(), round);
        }
        for (Invigilator invigilator : this.invigilators) {
            invigilatorsByExam.computeIfAbsent(invigilator.getExamId(), k -> new ArrayList<>()).add(invigilator);
            invigilatorsByTeacher.computeIfAbsent(invigilator.getTeacherId(), k -> new ArrayList<>()).add(invigilator);
        }
        for (TeacherLeave leave : this.leaves) {
            leavesByTeacher.computeIfAbsent(leave.getTeacherId(), k -> new ArrayList<>()).add(leave);
        }
    }

    public static ScheduleSnapshot of(List<Exam> exams, List<Invigilator> invigilators, List<Teacher> teachers,
                                      List<TeacherLeave> leaves, List<Classroom> classrooms, List<ExamRound> rounds) {
        return new ScheduleSnapshot(exams, invigilators, teachers, leaves, classrooms, rounds);
    }

    public List<Exam> getExams() {
        return exams;
    }

    public List<Invigilator> getInvigilators() {
        return invigilators;
    }

    public List<Teacher> getTeachers() {
        return teachers;
    }

    public List<TeacherLeave> getLeaves() {
        return leaves;
    }

    public List<Classroom> getClassrooms() {
        return classrooms;
    }

    public List<ExamRound> getRounds() {
        return rounds;
    }

    public Exam findExam(Long id) {
        return id == null ? null : examById.get(id);
    }

    public Teacher findTeacher(Long id) {
        return id == null ? null : teacherById.get(id);
    }

    public Classroom findClassroom(Long id) {
        return id == null ? null : classroomById.get(id);
    }

    public ExamRound findRound(Long id) {
        return id == null ? null : roundById.get(id);
    }

    public List<Invigilator> invigilatorsOfExam(Long examId) {
        return examId == null ? Collections.emptyList()
                : invigilatorsByExam.getOrDefault(examId, Collections.emptyList());
    }

    public List<Invigilator> invigilatorsOfTeacher(Long teacherId) {
        return teacherId == null ? Collections.emptyList()
                : invigilatorsByTeacher.getOrDefault(teacherId, Collections.emptyList());
    }

    public List<TeacherLeave> leavesOfTeacher(Long teacherId) {
        return teacherId == null ? Collections.emptyList()
                : leavesByTeacher.getOrDefault(teacherId, Collections.emptyList());
    }
}
