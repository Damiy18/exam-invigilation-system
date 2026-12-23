CREATE TABLE IF NOT EXISTS teacher (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '教师ID',
    name VARCHAR(50) NOT NULL COMMENT '教师姓名',
    dept VARCHAR(100) NULL COMMENT '所属院系',
    phone VARCHAR(30) NULL COMMENT '联系电话',
    title VARCHAR(50) NULL COMMENT '职称',
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='教师信息';

CREATE TABLE IF NOT EXISTS classroom (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '教室ID',
    code VARCHAR(30) NULL COMMENT '学校场地编号（唯一）',
    name VARCHAR(100) NOT NULL COMMENT '教室名称',
    campus VARCHAR(50) NULL COMMENT '校区',
    room_type VARCHAR(50) NULL COMMENT '场地类别',
    building VARCHAR(50) NULL COMMENT '楼号',
    floor_no VARCHAR(20) NULL COMMENT '楼层号',
    capacity INT NULL COMMENT '教室容量（原表座位数缺失/为0时用考试座位数补齐，仍无法确定时为空）',
    seat_count INT NULL COMMENT '原表座位数',
    exam_seat_count INT NULL COMMENT '原表考试座位数',
    need_count INT NOT NULL COMMENT '默认监考人数',
    borrowable TINYINT(1) NULL COMMENT '是否可借用：1是，0否',
    schedulable TINYINT(1) NULL COMMENT '是否可排课：1是，0否',
    using_department VARCHAR(500) NULL COMMENT '使用部门',
    owner_department VARCHAR(200) NULL COMMENT '托管部门',
    secondary_type VARCHAR(100) NULL COMMENT '场地二级类别',
    remark VARCHAR(500) NULL COMMENT '场地备注信息',
    PRIMARY KEY (id),
    UNIQUE KEY uk_classroom_code (code),
    KEY idx_classroom_room_type (room_type),
    KEY idx_classroom_building (building),
    CONSTRAINT ck_classroom_capacity CHECK (capacity IS NULL OR capacity > 0),
    CONSTRAINT ck_classroom_need_count CHECK (need_count > 0),
    CONSTRAINT ck_classroom_seat_count CHECK (seat_count IS NULL OR seat_count >= 0),
    CONSTRAINT ck_classroom_exam_seat_count CHECK (exam_seat_count IS NULL OR exam_seat_count >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='教室信息';

CREATE TABLE IF NOT EXISTS exam_round (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '批次ID',
    name VARCHAR(100) NOT NULL COMMENT '批次名称',
    start_date DATE NOT NULL COMMENT '开始日期',
    end_date DATE NOT NULL COMMENT '结束日期',
    exam_count INT NOT NULL COMMENT '考试次数',
    remark VARCHAR(500) NULL COMMENT '备注',
    PRIMARY KEY (id),
    CONSTRAINT ck_round_exam_count CHECK (exam_count > 0),
    CONSTRAINT ck_round_dates CHECK (start_date <= end_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='考试批次';

CREATE TABLE IF NOT EXISTS exam (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '考试ID',
    subject VARCHAR(100) NULL COMMENT '考试科目（由批次生成时为空，待编辑）',
    exam_date DATE NULL COMMENT '考试日期（由批次生成时为空，待编辑）',
    start_time TIME NULL COMMENT '开始时间（由批次生成时为空，待编辑）',
    end_time TIME NULL COMMENT '结束时间（由批次生成时为空，待编辑）',
    classroom_id BIGINT NULL COMMENT '考试教室',
    class_name VARCHAR(255) NULL COMMENT '考试班级',
    need_count INT NULL COMMENT '需监考人数',
    round_id BIGINT NULL COMMENT '所属批次',
    PRIMARY KEY (id),
    KEY idx_exam_round (round_id),
    KEY idx_exam_date (exam_date),
    KEY idx_exam_classroom (classroom_id),
    CONSTRAINT fk_exam_classroom FOREIGN KEY (classroom_id) REFERENCES classroom (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_exam_round FOREIGN KEY (round_id) REFERENCES exam_round (id)
        ON DELETE SET NULL ON UPDATE RESTRICT,
    CONSTRAINT ck_exam_need_count CHECK (need_count IS NULL OR need_count > 0),
    CONSTRAINT ck_exam_time CHECK (start_time IS NULL OR end_time IS NULL OR end_time > start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='考试场次';

CREATE TABLE IF NOT EXISTS teacher_leave (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '请假ID',
    teacher_id BIGINT NOT NULL COMMENT '教师ID',
    start_time DATETIME NOT NULL COMMENT '请假开始时间',
    end_time DATETIME NOT NULL COMMENT '请假结束时间',
    reason VARCHAR(500) NULL COMMENT '请假事由',
    PRIMARY KEY (id),
    KEY idx_leave_teacher (teacher_id),
    KEY idx_leave_time (start_time, end_time),
    CONSTRAINT fk_leave_teacher FOREIGN KEY (teacher_id) REFERENCES teacher (id)
        ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT ck_leave_time CHECK (end_time > start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='教师请假';

CREATE TABLE IF NOT EXISTS invigilator (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '监考安排ID',
    exam_id BIGINT NOT NULL COMMENT '考试ID',
    teacher_id BIGINT NOT NULL COMMENT '教师ID',
    is_chief TINYINT NOT NULL DEFAULT 0 COMMENT '是否主考：1主考，0副考',
    PRIMARY KEY (id),
    UNIQUE KEY uk_invigilator_exam_teacher (exam_id, teacher_id),
    KEY idx_invigilator_teacher (teacher_id),
    CONSTRAINT fk_invigilator_exam FOREIGN KEY (exam_id) REFERENCES exam (id)
        ON DELETE CASCADE ON UPDATE RESTRICT,
    CONSTRAINT fk_invigilator_teacher FOREIGN KEY (teacher_id) REFERENCES teacher (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_invigilator_chief CHECK (is_chief IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='监考安排';
