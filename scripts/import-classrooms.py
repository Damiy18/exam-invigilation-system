#!/usr/bin/env python3
"""把学校场地表（xlsx）转换为后端的教室初始化 JSON。

用法：
    python3 scripts/import-classrooms.py 文件1797955673329.xlsx

需要 openpyxl。原始表格不会被修改。
"""

import json
import sys
from collections import Counter
from pathlib import Path

from openpyxl import load_workbook


ROOT_DIR = Path(__file__).resolve().parent.parent
OUTPUT_FILE = ROOT_DIR / "backend/src/main/resources/db/classrooms-school.json"
DEFAULT_NEED_COUNT = 2


def text(value):
    if value is None:
        return None
    if isinstance(value, float) and value.is_integer():
        value = int(value)
    result = str(value).strip()
    return result or None


def integer(value, column, row_number):
    raw = text(value)
    if raw is None:
        return None
    try:
        result = int(float(raw))
    except ValueError as exc:
        raise ValueError(f"第 {row_number} 行“{column}”不是数字：{value!r}") from exc
    if result < 0:
        raise ValueError(f"第 {row_number} 行“{column}”不能为负数：{value!r}")
    return result


def boolean(value, column, row_number):
    raw = text(value)
    if raw is None:
        return None
    if raw == "是":
        return True
    if raw == "否":
        return False
    raise ValueError(f"第 {row_number} 行“{column}”只能是“是”或“否”：{value!r}")


def convert(source_file):
    workbook = load_workbook(source_file, data_only=True, read_only=False)
    sheet = workbook.active
    rows = list(sheet.iter_rows(values_only=True))
    if not rows:
        raise ValueError("表格为空")

    headers = [text(cell) for cell in rows[0]]
    required = ["场地编号", "场地名称", "校区", "场地类别", "座位数", "考试座位数", "楼号", "是否可借用", "是否可排课"]
    missing = [name for name in required if name not in headers]
    if missing:
        raise ValueError(f"缺少必需列：{', '.join(missing)}")

    records = []
    seen_codes = set()
    name_counts = Counter()
    for row_number, values in enumerate(rows[1:], start=2):
        if not any(value not in (None, "") for value in values):
            continue
        row = {header: value for header, value in zip(headers, values) if header}
        code = text(row.get("场地编号"))
        name = text(row.get("场地名称"))
        if not code or not name:
            raise ValueError(f"第 {row_number} 行缺少场地编号或场地名称")
        if code in seen_codes:
            raise ValueError(f"场地编号重复：{code}（第 {row_number} 行）")
        seen_codes.add(code)

        seat_count = integer(row.get("座位数"), "座位数", row_number)
        exam_seat_count = integer(row.get("考试座位数"), "考试座位数", row_number)
        # 系统的“教室容量”优先取原始座位数；原表缺失时用考试座位数补齐。
        capacity = seat_count if seat_count and seat_count > 0 else (
            exam_seat_count if exam_seat_count and exam_seat_count > 0 else None
        )
        name_counts[name] += 1
        records.append({
            "code": code,
            "name": name,
            "campus": text(row.get("校区")),
            "roomType": text(row.get("场地类别")),
            "building": text(row.get("楼号")),
            "floorNo": text(row.get("楼层号")),
            "seatCount": seat_count,
            "examSeatCount": exam_seat_count,
            "capacity": capacity,
            "needCount": DEFAULT_NEED_COUNT,
            "borrowable": boolean(row.get("是否可借用"), "是否可借用", row_number),
            "schedulable": boolean(row.get("是否可排课"), "是否可排课", row_number),
            "usingDepartment": text(row.get("使用部门")),
            "ownerDepartment": text(row.get("托管部门")),
            "secondaryType": text(row.get("场地二级类别")),
            "remark": text(row.get("场地备注信息")),
        })

    if not records:
        raise ValueError("没有可导入的教室记录")
    return records, name_counts


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        raise SystemExit(2)
    source_file = Path(sys.argv[1]).resolve()
    records, name_counts = convert(source_file)
    OUTPUT_FILE.write_text(json.dumps(records, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    duplicates = {name: count for name, count in name_counts.items() if count > 1}
    print(f"来源：{source_file}")
    print(f"输出：{OUTPUT_FILE}")
    print(f"导入记录：{len(records)} 间")
    print(f"教室容量可确定：{sum(1 for item in records if item['capacity'] is not None)} 间；"
          f"容量待补充：{sum(1 for item in records if item['capacity'] is None)} 间")
    print(f"可借用：{sum(1 for item in records if item['borrowable'] is True)} 间；"
          f"可排课：{sum(1 for item in records if item['schedulable'] is True)} 间")
    print(f"重名场地：{len(duplicates)} 组（按场地编号仍保持唯一）")
    print("提示：原表没有提供默认监考人数，导入时统一设为 "
          f"{DEFAULT_NEED_COUNT} 人，可在教室管理中逐间调整。")


if __name__ == "__main__":
    main()
