#!/usr/bin/env python3
"""高校监考安排管理系统 API 业务规则回归脚本。

前置条件：服务已启动，数据库为首次运行的演示数据（20 教师 / 652 间学校教室 / 1 批次 / 2 考试 / 2 请假，无监考安排）。
脚本会创建、修改并删除测试数据，请不要在正式数据上运行。
用法：API_BASE=http://127.0.0.1:8088/api python3 scripts/api-e2e.py
"""

import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime

BASE = os.environ.get('API_BASE', 'http://127.0.0.1:8088/api').rstrip('/')
PASSED = 0
OTHER_ROOM = 3
SEED_ROOM1 = 1


def call(method, path, body=None):
    data = None if body is None else json.dumps(body, ensure_ascii=False).encode('utf-8')
    req = urllib.request.Request(BASE + path, data=data, method=method,
                                 headers={'Content-Type': 'application/json; charset=utf-8'})
    try:
        with urllib.request.urlopen(req) as resp:
            raw = resp.read().decode('utf-8')
            return resp.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as err:
        raw = err.read().decode('utf-8')
        try:
            return err.code, json.loads(raw)
        except Exception:
            return err.code, raw


def ok(method, path, body=None):
    status, data = call(method, path, body)
    if status != 200:
        raise AssertionError(f'{method} {path} expected 200, got {status}: {data}')
    return data


def expect(status, method, path, body=None):
    actual, data = call(method, path, body)
    if actual != status:
        raise AssertionError(f'{method} {path} expected {status}, got {actual}: {data}')
    return data


def check(name, condition, detail=''):
    global PASSED
    if not condition:
        raise AssertionError(f'CHECK FAILED: {name} {detail}')
    PASSED += 1
    print(f'  ✓ {name}')


def ids(records):
    return [r['id'] for r in records]


def q(v):
    return urllib.parse.quote(str(v), safe='')


def exam_payload(**over):
    base = dict(subject='综合测试科目', examDate='2026-12-12', startTime='12:00:00', endTime='13:00:00',
                classroomId=OTHER_ROOM, className='测试班级', needCount=1, roundId=1)
    base.update(over)
    return base


def create_exam(**over):
    return ok('POST', '/exams', exam_payload(**over))


def add_teacher(exam_id, teacher_id):
    return call('POST', f'/arrangements/{exam_id}/invigilators', {'teacherId': teacher_id})


def detail(exam_id):
    return ok('GET', f'/arrangements/{exam_id}')


print('== 1. 初始化数据与严格区间边界 ==')
teachers = ok('GET', '/teachers/options')
classrooms = ok('GET', '/classrooms/options')
rounds = ok('GET', '/rounds/options')
exams = ok('GET', '/arrangements?size=100')
check('初始化 20 名教师', len(teachers) == 20, len(teachers))
check('初始化 652 间学校教室', len(classrooms) == 652, len(classrooms))
check('初始化 1 个批次', len(rounds) == 1, len(rounds))
check('初始化 2 场考试', exams['total'] == 2, exams['total'])
check('初始无监考安排', all(r['assignedCount'] == 0 for r in exams['records']))

exam1_seed = next(r for r in exams['records'] if r['id'] == 1)
exam2_seed = next(r for r in exams['records'] if r['id'] == 2)
SEED_ROOM1 = exam1_seed['classroomId']
exam2_room_id = exam2_seed['classroomId']
OTHER_ROOM = next(r['id'] for r in classrooms if r['id'] not in (SEED_ROOM1, exam2_room_id))
room_1206 = next(r for r in classrooms if r['code'] == '00222')
room_1101 = next(r for r in classrooms if r['code'] == '00007')
check('学校教室 1206 的容量/考试座位/借用信息已导入',
      room_1206['name'] == '1206' and room_1206['capacity'] == 60 and room_1206['examSeatCount'] == 30
      and room_1206['borrowable'] is False and room_1206['needCount'] == 2 and room_1206['roomType'] == '普通教室', room_1206)
check('学校教室 1101 的容量/考试座位/借用信息已导入',
      room_1101['name'] == '1101' and room_1101['capacity'] == 130 and room_1101['examSeatCount'] == 60
      and room_1101['borrowable'] is True and room_1101['schedulable'] is True, room_1101)
check('12 间学校教室容量待补充并允许为空', sum(1 for r in classrooms if r['capacity'] is None) == 12)
check('种子考试已映射到学校教室', exam1_seed['classroomName'] == '1206' and exam1_seed['classroomCode'] == '00222'
      and exam2_seed['classroomName'] == '1101' and exam2_seed['classroomCode'] == '00007', (exam1_seed['classroomName'], exam2_seed['classroomName']))
# 按关键字与学校字段筛选
kw = ok('GET', '/classrooms?keyword=' + q('1206'))
check('教室关键字可按名称/编号检索', kw['total'] == 1 and kw['records'][0]['code'] == '00222', kw['total'])
borrow_only = ok('GET', '/classrooms?page=1&size=200&borrowable=true&schedulable=true')
check('教室可按可借用/可排课筛选', borrow_only['total'] == 176 and all(r['borrowable'] and r['schedulable'] for r in borrow_only['records']), borrow_only['total'])
typerooms = ok('GET', '/classrooms?page=1&size=200&roomType=' + q('画室'))
check('教室可按场地类别筛选', typerooms['total'] == 40 and all(r['roomType'] == '画室' for r in typerooms['records']), typerooms['total'])

leaves = ok('GET', '/leaves?size=100')
check('初始化 2 条请假', leaves['total'] == 2, leaves['total'])
check('初始影响场次正确', sorted(r['affectedExamCount'] for r in leaves['records']) == [1, 1])

# 请假结束恰好等于考试开始 => 不重叠
boundary = ok('GET', '/leaves/preview?' + urllib.parse.urlencode({
    'teacherId': 2, 'startTime': '2026-12-12T14:00:00', 'endTime': '2026-12-12T15:00:00'}))
check('区间边界：请假结束等于考试开始不算影响', boundary['affectedExamCount'] == 0, boundary)
just_overlap = ok('GET', '/leaves/preview?' + urllib.parse.urlencode({
    'teacherId': 2, 'startTime': '2026-12-12T14:00:00', 'endTime': '2026-12-12T15:01:00'}))
check('严格重叠：晚一分钟即影响', just_overlap['affectedExamCount'] == 1, just_overlap)
end_boundary = ok('GET', '/leaves/preview?' + urllib.parse.urlencode({
    'teacherId': 1, 'startTime': '2026-12-12T11:00:00', 'endTime': '2026-12-12T12:00:00'}))
check('区间边界：请假开始等于考试结束不算影响', end_boundary['affectedExamCount'] == 0, end_boundary)
check('非法请假区间被拒绝', call('GET', '/leaves/preview?' + urllib.parse.urlencode({
    'teacherId': 1, 'startTime': '2026-12-12T12:00:00', 'endTime': '2026-12-12T11:00:00'}))[0] == 400)

print('== 2. 基础 CRUD 与数据校验 ==')
expect(400, 'POST', '/teachers', {'name': '   '})
t = ok('POST', '/teachers', {'name': '边界测试教师', 'dept': '测试学院', 'phone': '13900000001', 'title': '讲师'})
check('新增教师', t['name'] == '边界测试教师')
t = ok('PUT', f"/teachers/{t['id']}", {'name': '边界测试教师改', 'dept': None, 'phone': '', 'title': '副教授'})
check('修改教师并清空可空字段', t['dept'] is None and t['phone'] is None and t['title'] == '副教授', t)
ok('DELETE', f"/teachers/{t['id']}")

expect(409, 'DELETE', f'/classrooms/{SEED_ROOM1}')
expect(400, 'POST', '/classrooms', {'name': '坏教室', 'capacity': 0, 'needCount': 2})
expect(400, 'POST', '/classrooms', {'name': '坏教室', 'capacity': 30, 'needCount': 0})
c = ok('POST', '/classrooms', {'name': '测试教室999', 'capacity': 30, 'needCount': 2})
c = ok('PUT', f"/classrooms/{c['id']}", {'name': '测试教室999改', 'capacity': 35, 'needCount': 3})
check('修改教室', c['needCount'] == 3)
ok('DELETE', f"/classrooms/{c['id']}")

print('== 3. 批次生成、防重复、日期范围 ==')
expect(400, 'POST', '/rounds', {'name': '坏批次', 'startDate': '2027-01-12', 'endDate': '2027-01-10', 'examCount': 1})
expect(400, 'POST', '/rounds', {'name': '坏批次', 'startDate': '2027-01-10', 'endDate': '2027-01-12', 'examCount': 0})
round2 = ok('POST', '/rounds', {'name': '测试生成批次', 'startDate': '2027-01-10', 'endDate': '2027-01-12', 'examCount': 2, 'remark': '生成测试'})
gen = ok('POST', f"/rounds/{round2['id']}/generate")
check('一键生成指定数量空白场次', gen['generatedCount'] == 2)
gen_exams = ok('GET', f"/exams?roundId={round2['id']}&size=100")
check('生成场次仅关联批次', gen_exams['total'] == 2 and all((not r['complete']) and r['status'] == 'DRAFT' and r['roundId'] == round2['id'] and r['subject'] is None for r in gen_exams['records']))
err = expect(409, 'POST', f"/rounds/{round2['id']}/generate")
check('重复生成被拦截', err['code'] == 'ROUND_ALREADY_GENERATED')
check('重复生成后数量不变', ok('GET', f"/exams?roundId={round2['id']}&size=100")['total'] == 2)
g1 = gen_exams['records'][0]['id']
g2 = gen_exams['records'][1]['id']
expect(400, 'PUT', f'/exams/{g1}', exam_payload(roundId=round2['id'], examDate='2027-01-13', subject='范围外考试'))
filled = ok('PUT', f'/exams/{g1}', {
    'subject': '生成后填写科目', 'examDate': '2027-01-10', 'startTime': '09:00:00', 'endTime': '10:00:00',
    'classroomId': OTHER_ROOM, 'className': '生成测试班', 'needCount': 1, 'roundId': round2['id']})
check('待编辑场次完善后可完整保存', filled['complete'] and filled['subject'] == '生成后填写科目')
expect(409, 'PUT', f"/rounds/{round2['id']}", {'name': round2['name'], 'startDate': '2027-01-11', 'endDate': '2027-01-12', 'examCount': 2, 'remark': round2['remark']})
r2 = ok('PUT', f"/rounds/{round2['id']}", {'name': '测试生成批次改', 'startDate': '2027-01-10', 'endDate': '2027-01-12', 'examCount': 2, 'remark': '改名'})
check('不改变日期的批次编辑成功', r2['name'] == '测试生成批次改')
removed = ok('DELETE', f"/rounds/{round2['id']}")
check('删除批次保留考试并解除关联', '保留 2 场' in removed['message'], removed)
row_g1 = ok('GET', f'/exams/{g1}')
check('删除批次后考试保留且 roundId 置空', row_g1['roundId'] is None and row_g1['id'] == g1, row_g1)
ok('DELETE', f'/exams/{g1}')
ok('DELETE', f'/exams/{g2}')

print('== 4. 考试基础校验与辅助场次 ==')
expect(400, 'POST', '/exams', exam_payload(subject='  '))
expect(400, 'POST', '/exams', exam_payload(endTime='11:30:00'))
expect(400, 'POST', '/exams', exam_payload(needCount=0))
expect(400, 'POST', '/exams', exam_payload(classroomId=None))
expect(400, 'POST', '/exams', exam_payload(roundId=1, examDate='2026-12-13'))
expect(400, 'POST', '/exams', exam_payload(roundId=99999))
# 三个新场次
exam_b = create_exam(subject='同批次同教室测试', examDate='2026-12-12', startTime='14:00:00', endTime='15:00:00', classroomId=SEED_ROOM1, needCount=1, roundId=1)
exam_c = create_exam(subject='批次均衡测试', examDate='2026-12-12', startTime='18:00:00', endTime='19:00:00', classroomId=OTHER_ROOM, needCount=1, roundId=1)
exam_d = create_exam(subject='无批次均衡测试', examDate='2026-12-13', startTime='09:00:00', endTime='10:00:00', classroomId=OTHER_ROOM, needCount=1, roundId=None)
exam_x = create_exam(subject='时间边界测试', examDate='2026-12-12', startTime='11:00:00', endTime='12:00:00', classroomId=SEED_ROOM1, needCount=1, roundId=None)
check('新增考试场次', exam_b['complete'] and exam_d['roundId'] is None)

print('== 5. 自动排考、均衡与已排满 ==')
auto1 = ok('POST', '/arrangements/1/auto-arrange')
check('自动排考成功', auto1['success'] and auto1['assignedCount'] == 2, auto1)
check('请假教师被过滤（张伟未安排到四级）', auto1['newlyAssignedTeachers'] == ['王芳', '李强'], auto1['newlyAssignedTeachers'])
d1 = detail(1)
check('第一位新安排教师为主考', d1['assigned'][0]['name'] == '王芳' and d1['assigned'][0]['isChief'] is True)
check('同一场无重复且无冲突', d1['status'] == 'FULL' and not d1['hasConflict'])
check('排满后主考唯一', sum(1 for x in d1['assigned'] if x['isChief']) == 1)
full_again = ok('POST', '/arrangements/1/auto-arrange')
check('已排满不再执行', not full_again['success'] and full_again['code'] == 'ALREADY_FULL' and '本场已排满' in full_again['message'], full_again)
d1_after = detail(1)
check('已排满调用后安排未变化', d1_after['assignedCount'] == 2 and [x['teacherId'] for x in d1_after['assigned']] == [x['teacherId'] for x in d1['assigned']])
auto2 = ok('POST', '/arrangements/2/auto-arrange')
check('第二场自动排考按均衡与请假过滤', auto2['success'] and auto2['newlyAssignedTeachers'] == ['张伟', '刘洋'], auto2['newlyAssignedTeachers'])
auto_b = ok('POST', f"/arrangements/{exam_b['id']}/auto-arrange")
check('有批次按当前批次监考次数升序（陈静优先于已有 1 次的教师）', auto_b['success'] and auto_b['newlyAssignedTeachers'] == ['陈静'], auto_b)
auto_c = ok('POST', f"/arrangements/{exam_c['id']}/auto-arrange")
check('当前批次 0 次教师优先且 ID 升序（杨帆）', auto_c['success'] and auto_c['newlyAssignedTeachers'] == ['杨帆'], auto_c)
auto_d = ok('POST', f"/arrangements/{exam_d['id']}/auto-arrange")
check('无批次按全部考试次数升序（赵敏）', auto_d['success'] and auto_d['newlyAssignedTeachers'] == ['赵敏'], auto_d)

print('== 6. 手动添加约束与后端二次校验 ==')
# B 扩额至 2 人后，测试同批次同教室重复与请假冲突
ok('PUT', f"/exams/{exam_b['id']}", {
    'subject': exam_b['subject'], 'examDate': exam_b['examDate'], 'startTime': exam_b['startTime'], 'endTime': exam_b['endTime'],
    'classroomId': exam_b['classroomId'], 'className': exam_b['className'], 'needCount': 2, 'roundId': exam_b['roundId']})
st, err = add_teacher(exam_b['id'], 3)  # 李强：同批次同教室已有四级
check('同批次同教室重复被后端拦截', st == 409 and err['code'] == 'INVIGILATOR_CONSTRAINT_VIOLATION' and any(r['type'] == 'BATCH_ROOM_CONFLICT' for r in err['details']), err)
st, err = add_teacher(exam_b['id'], 2)  # 王芳：14-18 请假，且同批次同教室
check('请假冲突被后端拦截并列出原因', st == 409 and any(r['type'] == 'LEAVE_CONFLICT' for r in err['details']), err)
st, okadd = add_teacher(exam_x['id'], 2)
check('边界不冲突：11:00 开始的考试可安排已有 09-11 监考的教师', st == 200, okadd)
dx = detail(exam_x['id'])
check('手动第一位默认主考', dx['assigned'][0]['isChief'] is True and dx['assigned'][0]['name'] == '王芳')
# 修改 X 为 10:30 开始会与 exam1 时间冲突
st, err = call('PUT', f"/exams/{exam_x['id']}", {
    'subject': exam_x['subject'], 'examDate': exam_x['examDate'], 'startTime': '10:30:00', 'endTime': '12:00:00',
    'classroomId': exam_x['classroomId'], 'className': exam_x['className'], 'needCount': 1, 'roundId': None})
check('修改考试时间引发时间冲突时禁止保存', st == 409 and err['code'] == 'EXAM_UPDATE_CONFLICT' and any(v['teacherName'] == '王芳' for v in err['details']), err)
check('冲突修改未落库', ok('GET', f"/exams/{exam_x['id']}")['startTime'] == '11:00:00')
# 新无批次场次，安排李强后改到同批次同教室
exam_y = create_exam(subject='改批次重复测试', examDate='2026-12-12', startTime='19:30:00', endTime='20:00:00', classroomId=SEED_ROOM1, needCount=1, roundId=None)
st, _ = add_teacher(exam_y['id'], 3)
check('无批次同教室不构成批次重复', st == 200)
st, err = call('PUT', f"/exams/{exam_y['id']}", {
    'subject': exam_y['subject'], 'examDate': exam_y['examDate'], 'startTime': exam_y['startTime'], 'endTime': exam_y['endTime'],
    'classroomId': SEED_ROOM1, 'className': exam_y['className'], 'needCount': 1, 'roundId': 1})
check('修改批次导致同批次同教室重复时禁止保存', st == 409 and any(r['type'] == 'BATCH_ROOM_CONFLICT' for v in err['details'] for r in v['reasons']), err)

print('== 7. 请假保存保留记录并实时标记异常 ==')
# 李强已安排到 exam1（09-11）。新增 09:30-10:00 请假
leave = ok('POST', '/leaves', {'teacherId': 3, 'startTime': '2026-12-12T09:30:00', 'endTime': '2026-12-12T10:00:00', 'reason': '冲突测试请假'})
check('请假允许保存并返回影响', leave['impact']['affectedExamCount'] >= 1 and leave['impact']['conflictExamCount'] >= 1, leave['message'])
check('请假保存提示已有监考冲突', '已安排该教师' in leave['message'], leave['message'])
d1 = detail(1)
check('已有监考记录保留不自动删除', d1['assignedCount'] == 2 and any(x['teacherId'] == 3 for x in d1['assigned']))
check('存在异常优先于已排满', d1['status'] == 'CONFLICT' and d1['hasConflict'])
li = next(x for x in d1['assigned'] if x['teacherId'] == 3)
check('异常教师及请假原因实时显示', li['status'] == 'CONFLICT' and any(r['type'] == 'LEAVE_CONFLICT' for r in li['reasons']), li)
row1 = ok('GET', '/arrangements?size=100')
row1 = next(r for r in row1['records'] if r['id'] == 1)
check('列表状态同步为存在异常', row1['status'] == 'CONFLICT' and row1['assignedCount'] == 2 and row1['needCount'] == 2)
# 列表状态筛选
only_conflict = ok('GET', '/arrangements?size=100&status=CONFLICT')
check('按异常状态筛选生效', any(r['id'] == 1 for r in only_conflict['records']) and all(r['status'] == 'CONFLICT' for r in only_conflict['records']))
ok('DELETE', f"/leaves/{leave['leave']['id']}")
d1 = detail(1)
check('删除请假后异常自动清除、原安排仍在', d1['status'] == 'FULL' and d1['assignedCount'] == 2 and not d1['hasConflict'], d1['status'])
# 修改请假：先建不重叠的，再改到重叠
lv = ok('POST', '/leaves', {'teacherId': 3, 'startTime': '2026-12-12T12:00:00', 'endTime': '2026-12-12T12:30:00', 'reason': '稍后修改'})
check('未重叠请假不影响考试', lv['impact']['affectedExamCount'] == 0)
lv = ok('PUT', f"/leaves/{lv['leave']['id']}", {'teacherId': 3, 'startTime': '2026-12-12T09:30:00', 'endTime': '2026-12-12T10:00:00', 'reason': '修改为重叠'})
check('修改请假后重新计算影响', lv['impact']['conflictExamCount'] >= 1 and detail(1)['status'] == 'CONFLICT')
ok('DELETE', f"/leaves/{lv['leave']['id']}")

print('== 8. 修改考试时间/教室完整重校验 ==')
st, err = call('PUT', '/exams/1', {
    'subject': '大学英语四级', 'examDate': '2026-12-12', 'startTime': '15:30:00', 'endTime': '16:30:00',
    'classroomId': SEED_ROOM1, 'className': '2024级大学英语四级（校本部）', 'needCount': 2, 'roundId': 1})
check('修改时间导致请假冲突时禁止保存', st == 409 and err['code'] == 'EXAM_UPDATE_CONFLICT' and {v['teacherName'] for v in err['details']} == {'王芳'} and any(r['type'] == 'LEAVE_CONFLICT' for r in err['details'][0]['reasons']), err)
check('禁止保存后原时间未变', ok('GET', '/exams/1')['startTime'] == '09:00:00')
# 合法改时间：王芳 14-18 请假，12-13 不冲突；两场不重叠
valid_edit = ok('PUT', '/exams/1', {
    'subject': '大学英语四级', 'examDate': '2026-12-12', 'startTime': '12:00:00', 'endTime': '13:00:00',
    'classroomId': SEED_ROOM1, 'className': '2024级大学英语四级（校本部）', 'needCount': 2, 'roundId': 1})
check('全部教师仍满足约束时允许保存', valid_edit['startTime'] == '12:00:00' and valid_edit['assignedCount'] == 2 and valid_edit['status'] == 'FULL', valid_edit)
# 其他基本信息修改不触发“必须全部无冲突”的限制：先人为制造异常，再改人数/科目仍可保存
lv2 = ok('POST', '/leaves', {'teacherId': 3, 'startTime': '2026-12-12T12:30:00', 'endTime': '2026-12-12T12:45:00', 'reason': '仅测试'})
check('先制造异常', detail(1)['status'] == 'CONFLICT')
other_edit = ok('PUT', '/exams/1', {
    'subject': '大学英语四级（改名）', 'examDate': '2026-12-12', 'startTime': '12:00:00', 'endTime': '13:00:00',
    'classroomId': SEED_ROOM1, 'className': '2024级大学英语四级（校本部）', 'needCount': 2, 'roundId': 1})
check('仅修改科目等非时间/教室字段不被异常阻断', other_edit['subject'] == '大学英语四级（改名）' and other_edit['status'] == 'CONFLICT')
ok('DELETE', f"/leaves/{lv2['leave']['id']}")

print('== 9. 可用教师不足：不部分写入 ==')
exam_f = create_exam(subject='缺口测试25', examDate='2027-02-01', startTime='09:00:00', endTime='10:00:00', classroomId=OTHER_ROOM, needCount=25, roundId=None)
res_f = ok('POST', f"/arrangements/{exam_f['id']}/auto-arrange")
check('不足时明确提示缺少人数', (not res_f['success']) and res_f['code'] == 'INSUFFICIENT_TEACHERS' and res_f['message'] == '可用教师不足，还差5人' and res_f['shortageCount'] == 5, res_f)
check('不足时不写入任何自动安排', detail(exam_f['id'])['assignedCount'] == 0)

exam_g = create_exam(subject='缺口测试21', examDate='2027-02-01', startTime='11:00:00', endTime='12:00:00', classroomId=OTHER_ROOM, needCount=21, roundId=None)
st, _ = add_teacher(exam_g['id'], 1)
check('缺口测试已有 1 人手动安排', st == 200)
res_g = ok('POST', f"/arrangements/{exam_g['id']}/auto-arrange")
check('已有部分安排时只补缺口且不足不写', (not res_g['success']) and res_g['message'] == '可用教师不足，还差1人' and res_g['requiredCount'] == 20 and res_g['availableCount'] == 19 and res_g['assignedCount'] == 1, res_g)
dg = detail(exam_g['id'])
check('不足后仍只保留原有 1 人', dg['assignedCount'] == 1 and dg['assigned'][0]['name'] == '张伟')

print('== 10. 自动补排保留已有、主考递补与超额/满员 ==')
exam_e = create_exam(subject='主考管理测试', examDate='2027-03-01', startTime='09:00:00', endTime='10:00:00', classroomId=OTHER_ROOM, needCount=2, roundId=None)
st, msg = add_teacher(exam_e['id'], 1)
de = detail(exam_e['id'])
check('手动第一位安排默认主考', de['assignedCount'] == 1 and de['assigned'][0]['isChief'] and de['assigned'][0]['name'] == '张伟')
res_e = ok('POST', f"/arrangements/{exam_e['id']}/auto-arrange")
de = detail(exam_e['id'])
check('自动补排只补缺口并保留原主考', res_e['success'] and res_e['newlyAssignedCount'] == 1 and de['assignedCount'] == 2 and de['assigned'][0]['isChief'] and de['assigned'][0]['name'] == '张伟', res_e)
deputy = next(x for x in de['assigned'] if not x['isChief'])
chief = next(x for x in de['assigned'] if x['isChief'])
ok('DELETE', f"/arrangements/{exam_e['id']}/invigilators/{chief['invigilatorId']}")
de = detail(exam_e['id'])
check('删除主考后剩余第一位自动递补', de['assignedCount'] == 1 and de['assigned'][0]['isChief'] is True and de['assigned'][0]['invigilatorId'] == deputy['invigilatorId'], de['assigned'])
ok('DELETE', f"/arrangements/{exam_e['id']}/invigilators/{deputy['invigilatorId']}")
de = detail(exam_e['id'])
check('删除最后一名后无主考', de['assignedCount'] == 0 and not any(x['isChief'] for x in de['assigned']))
# 满员与超额后手动添加上限
st, _ = add_teacher(exam_e['id'], 1)
check('重新手动添加为主考', st == 200)
st, _ = add_teacher(exam_e['id'], 2)
check('手动添加核心条件校验通过', st == 200)
st, err = add_teacher(exam_e['id'], 3)
check('已满后不允许手动添加', st == 409 and err['code'] == 'EXAM_FULL', err)
de = detail(exam_e['id'])
check('本场满员', de['status'] == 'FULL' and not de['canAddInvigilator'])
# 清空安排
cleared = ok('DELETE', f"/arrangements/{exam_e['id']}/invigilators")
check('清空本场全部监考记录', '已清空' in cleared['message'] and detail(exam_e['id'])['assignedCount'] == 0, cleared)
# 超额安排：提高需求再降低
st, _ = add_teacher(exam_e['id'], 1)
st, _ = add_teacher(exam_e['id'], 2)
# need=2 已满；把 need 改为 1 -> 已有 2 人超额；这是非时间/教室修改，应允许，展示超额状态
over = ok('PUT', f"/exams/{exam_e['id']}", {
    'subject': exam_e['subject'], 'examDate': exam_e['examDate'], 'startTime': exam_e['startTime'], 'endTime': exam_e['endTime'],
    'classroomId': exam_e['classroomId'], 'className': exam_e['className'], 'needCount': 1, 'roundId': None})
check('降低需监考人数后显示超额安排', over['status'] == 'OVER' and over['overstaffed'] and over['assignedCount'] == 2 and over['needCount'] == 1, over)
check('超额安排仍不允许继续手动添加', add_teacher(exam_e['id'], 3)[0] == 409)

print('== 11. 教师删除：影响提示、确认、级联清理与主考重新计算 ==')
t2 = ok('POST', '/teachers', {'name': '待删除测试教师', 'dept': '测试学院', 'phone': None, 'title': '助教'})
exam_h = create_exam(subject='教师删除测试', examDate='2027-04-01', startTime='09:00:00', endTime='10:00:00', classroomId=OTHER_ROOM, needCount=2, roundId=None)
check('安排待删除教师为主考', add_teacher(exam_h['id'], t2['id'])[0] == 200)
check('安排另一教师为副考', add_teacher(exam_h['id'], 3)[0] == 200)
lv3 = ok('POST', '/leaves', {'teacherId': t2['id'], 'startTime': '2027-04-01T09:00:00', 'endTime': '2027-04-01T10:00:00', 'reason': '删除影响测试'})
check('教师删除前存在请假与监考异常', lv3['impact']['conflictExamCount'] == 1 and detail(exam_h['id'])['status'] == 'CONFLICT')
impact = ok('GET', f"/teachers/{t2['id']}/delete-impact")
check('删除影响接口返回完整信息', impact['assignmentCount'] == 1 and impact['leaveCount'] == 1 and impact['affectedExamCount'] == 1 and impact['chiefReplacementCount'] == 1, impact)
err = expect(409, 'DELETE', f"/teachers/{t2['id']}")
check('未确认时后端拒绝清理有安排的教师', err['code'] == 'TEACHER_HAS_ASSIGNMENTS')
ok('DELETE', f"/teachers/{t2['id']}?confirmAssignments=true")
dh = detail(exam_h['id'])
check('确认后清理监考及请假并递补主考', dh['assignedCount'] == 1 and dh['assigned'][0]['name'] == '李强' and dh['assigned'][0]['isChief'] is True and not dh['hasConflict'], dh)
expect(404, 'GET', f"/leaves/{lv3['leave']['id']}/impact")
t3 = ok('POST', '/teachers', {'name': '无安排删除测试', 'dept': None, 'phone': None, 'title': None})
ok('DELETE', f"/teachers/{t3['id']}")

print('== 12. 删除考试级联清理 ==')
check('删除有监考的考试', ok('GET', f"/exams/{exam_x['id']}")['assignedCount'] == 1)
removed_x = ok('DELETE', f"/exams/{exam_x['id']}")
check('删除考试消息含级联监考数量', '级联删除 1 条监考安排' in removed_x['message'], removed_x)
expect(404, 'GET', f'/arrangements/{exam_x["id"]}')

print(f'\nALL {PASSED} CHECKS PASSED')
