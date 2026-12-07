import apiClient from './apiClient';

export interface HrSummary {
  employees: number;
  attendanceToday: number;
  pendingLeave: number;
  activeContracts: number;
}

export interface HrAttendance {
  id: number;
  employeeUserId: number;
  employeeId?: string;
  employeeName: string;
  department?: string;
  workDate: string;
  checkIn?: string;
  checkOut?: string;
  status: string;
  notes?: string;
}

export interface HrLeave {
  id: number;
  employeeUserId: number;
  employeeId?: string;
  employeeName: string;
  leaveType: string;
  startDate: string;
  endDate: string;
  reason?: string;
  status: string;
  reviewNote?: string;
}

export interface HrContract {
  id: number;
  employeeUserId: number;
  employeeId?: string;
  employeeName: string;
  contractNumber: string;
  contractType: string;
  startDate: string;
  endDate?: string;
  status: string;
  notes?: string;
}

const data = <T>(response: { data: { data: T } }) => response.data.data;

export const hrApi = {
  summary: async () => data<HrSummary>(await apiClient.get('/hr/summary')),
  attendance: async () => data<HrAttendance[]>(await apiClient.get('/hr/attendance')),
  saveAttendance: async (request: {
    employeeUserId: number;
    workDate: string;
    checkIn?: string;
    checkOut?: string;
    status: string;
    notes?: string;
  }) => data<HrAttendance>(await apiClient.post('/hr/attendance', request)),
  leaves: async () => data<HrLeave[]>(await apiClient.get('/hr/leave')),
  createLeave: async (request: {
    employeeUserId: number;
    leaveType: string;
    startDate: string;
    endDate: string;
    reason?: string;
  }) => data<HrLeave>(await apiClient.post('/hr/leave', request)),
  reviewLeave: async (id: number, decision: 'approve' | 'reject', note?: string) =>
    data<HrLeave>(await apiClient.post(`/hr/leave/${id}/${decision}`, { note })),
  contracts: async () => data<HrContract[]>(await apiClient.get('/hr/contracts')),
  createContract: async (request: {
    employeeUserId: number;
    contractType: string;
    startDate: string;
    endDate?: string;
    notes?: string;
  }) => data<HrContract>(await apiClient.post('/hr/contracts', request)),
};
