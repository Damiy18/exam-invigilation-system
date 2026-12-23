import http from './http'

export const teacherApi = {
  page: (params) => http.get('/teachers', { params }),
  options: () => http.get('/teachers/options'),
  get: (id) => http.get(`/teachers/${id}`),
  deleteImpact: (id) => http.get(`/teachers/${id}/delete-impact`),
  create: (data) => http.post('/teachers', data),
  update: (id, data) => http.put(`/teachers/${id}`, data),
  remove: (id, confirmAssignments = false) =>
    http.delete(`/teachers/${id}`, { params: { confirmAssignments } })
}

export const classroomApi = {
  page: (params) => http.get('/classrooms', { params }),
  options: () => http.get('/classrooms/options'),
  create: (data) => http.post('/classrooms', data),
  update: (id, data) => http.put(`/classrooms/${id}`, data),
  remove: (id) => http.delete(`/classrooms/${id}`)
}

export const roundApi = {
  page: (params) => http.get('/rounds', { params }),
  options: () => http.get('/rounds/options'),
  detail: (id) => http.get(`/rounds/${id}`),
  create: (data) => http.post('/rounds', data),
  update: (id, data) => http.put(`/rounds/${id}`, data),
  remove: (id) => http.delete(`/rounds/${id}`),
  generate: (id) => http.post(`/rounds/${id}/generate`)
}

export const examApi = {
  page: (params) => http.get('/exams', { params }),
  get: (id) => http.get(`/exams/${id}`),
  create: (data) => http.post('/exams', data),
  update: (id, data, config = {}) => http.put(`/exams/${id}`, data, config),
  remove: (id) => http.delete(`/exams/${id}`)
}

export const leaveApi = {
  page: (params) => http.get('/leaves', { params }),
  preview: (params, config = {}) => http.get('/leaves/preview', { params, ...config }),
  impact: (id) => http.get(`/leaves/${id}/impact`),
  create: (data) => http.post('/leaves', data),
  update: (id, data) => http.put(`/leaves/${id}`, data),
  remove: (id) => http.delete(`/leaves/${id}`)
}

export const arrangementApi = {
  page: (params) => http.get('/arrangements', { params }),
  detail: (examId) => http.get(`/arrangements/${examId}`),
  autoArrange: (examId) => http.post(`/arrangements/${examId}/auto-arrange`),
  addInvigilator: (examId, teacherId) =>
    http.post(`/arrangements/${examId}/invigilators`, { teacherId }),
  removeInvigilator: (examId, invigilatorId) =>
    http.delete(`/arrangements/${examId}/invigilators/${invigilatorId}`),
  clear: (examId) => http.delete(`/arrangements/${examId}/invigilators`)
}
