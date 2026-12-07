'use client';

import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Check, ClipboardCheck, FileText, Users } from 'lucide-react';
import Button from '@/components/ui/Button';
import DataTable, { type Column } from '@/components/ui/DataTable';
import Input from '@/components/ui/Input';
import PageHeader from '@/components/ui/PageHeader';
import QueryErrorNotice from '@/components/ui/QueryErrorNotice';
import Select from '@/components/ui/Select';
import StatCard from '@/components/ui/StatCard';
import { useToast } from '@/components/ui/ToastProvider';
import { fetchAllPages } from '@/lib/api/apiClient';
import { extractErrorMessage } from '@/lib/api/response';
import { hrApi, type HrAttendance, type HrContract, type HrLeave } from '@/lib/api/hrApi';

interface EmployeeOption {
  id: number;
  fullName: string;
  employeeId?: string;
  department?: string;
}

const today = () => new Date().toISOString().slice(0, 10);

export default function HrPage() {
  const queryClient = useQueryClient();
  const { toast } = useToast();
  const [attendanceEmployeeId, setAttendanceEmployeeId] = useState('');
  const [leaveEmployeeId, setLeaveEmployeeId] = useState('');
  const [contractEmployeeId, setContractEmployeeId] = useState('');
  const [attendanceStatus, setAttendanceStatus] = useState('PRESENT');
  const [checkIn, setCheckIn] = useState('09:00');
  const [checkOut, setCheckOut] = useState('');
  const [leaveType, setLeaveType] = useState('ANNUAL');
  const [leaveStart, setLeaveStart] = useState(today());
  const [leaveEnd, setLeaveEnd] = useState(today());
  const [leaveReason, setLeaveReason] = useState('');
  const [contractType, setContractType] = useState('PERMANENT');
  const [contractStart, setContractStart] = useState(today());

  const summary = useQuery({ queryKey: ['hr-summary'], queryFn: hrApi.summary });
  const attendance = useQuery({ queryKey: ['hr-attendance'], queryFn: hrApi.attendance });
  const leaves = useQuery({ queryKey: ['hr-leaves'], queryFn: hrApi.leaves });
  const contracts = useQuery({ queryKey: ['hr-contracts'], queryFn: hrApi.contracts });
  const employees = useQuery({
    queryKey: ['hr-employee-options'],
    queryFn: () => fetchAllPages<EmployeeOption>('/staff', { size: 200 }),
  });

  const refresh = async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['hr-summary'] }),
      queryClient.invalidateQueries({ queryKey: ['hr-attendance'] }),
      queryClient.invalidateQueries({ queryKey: ['hr-leaves'] }),
      queryClient.invalidateQueries({ queryKey: ['hr-contracts'] }),
    ]);
  };
  const showError = (title: string, error: unknown) =>
    toast('error', title, extractErrorMessage(error, 'The request could not be completed.'));

  const attendanceMutation = useMutation({
    mutationFn: () => hrApi.saveAttendance({
      employeeUserId: Number(attendanceEmployeeId),
      workDate: today(),
      checkIn: checkIn || undefined,
      checkOut: checkOut || undefined,
      status: attendanceStatus,
    }),
    onSuccess: async () => {
      await refresh();
      toast('success', 'Attendance saved');
    },
    onError: error => showError('Attendance failed', error),
  });
  const leaveMutation = useMutation({
    mutationFn: () => hrApi.createLeave({
      employeeUserId: Number(leaveEmployeeId),
      leaveType,
      startDate: leaveStart,
      endDate: leaveEnd,
      reason: leaveReason || undefined,
    }),
    onSuccess: async () => {
      await refresh();
      setLeaveReason('');
      toast('success', 'Leave request submitted');
    },
    onError: error => showError('Leave request failed', error),
  });
  const reviewMutation = useMutation({
    mutationFn: ({ id, decision }: { id: number; decision: 'approve' | 'reject' }) =>
      hrApi.reviewLeave(id, decision),
    onSuccess: async (_, variables) => {
      await refresh();
      toast('success', `Leave ${variables.decision === 'approve' ? 'approved' : 'rejected'}`);
    },
    onError: error => showError('Leave review failed', error),
  });
  const contractMutation = useMutation({
    mutationFn: () => hrApi.createContract({
      employeeUserId: Number(contractEmployeeId),
      contractType,
      startDate: contractStart,
    }),
    onSuccess: async () => {
      await refresh();
      toast('success', 'Employment contract recorded');
    },
    onError: error => showError('Contract creation failed', error),
  });

  const employeeOptions = (employees.data ?? []).map(employee => ({
    value: String(employee.id),
    label: `${employee.fullName}${employee.employeeId ? ` (${employee.employeeId})` : ''}`,
  }));
  const loadErrors = [
    { resource: 'HR summary', failed: summary.isError, error: summary.error },
    { resource: 'Attendance records', failed: attendance.isError, error: attendance.error },
    { resource: 'Leave requests', failed: leaves.isError, error: leaves.error },
    { resource: 'Employment contracts', failed: contracts.isError, error: contracts.error },
    { resource: 'Employees', failed: employees.isError, error: employees.error },
  ];
  const attendanceColumns: Column<HrAttendance>[] = [
    { key: 'employeeName', label: 'Employee' },
    { key: 'employeeId', label: 'Employee ID' },
    { key: 'workDate', label: 'Date' },
    { key: 'checkIn', label: 'Check in' },
    { key: 'checkOut', label: 'Check out' },
    { key: 'status', label: 'Status' },
  ];
  const leaveColumns: Column<HrLeave>[] = [
    { key: 'employeeName', label: 'Employee' },
    { key: 'leaveType', label: 'Type' },
    { key: 'startDate', label: 'From' },
    { key: 'endDate', label: 'To' },
    { key: 'status', label: 'Status' },
    { key: 'reason', label: 'Reason' },
  ];
  const contractColumns: Column<HrContract>[] = [
    { key: 'employeeName', label: 'Employee' },
    { key: 'contractNumber', label: 'Contract' },
    { key: 'contractType', label: 'Type' },
    { key: 'startDate', label: 'Start date' },
    { key: 'endDate', label: 'End date' },
    { key: 'status', label: 'Status' },
  ];

  return (
    <div className="space-y-6">
      <PageHeader title="Human Resources" subtitle="Attendance, leave requests, employee contracts, and payroll remain linked to staff records." />
      <QueryErrorNotice errors={loadErrors} />
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard title="Employees" value={summary.data?.employees ?? '…'} icon={<Users size={20} />} color="blue" />
        <StatCard title="Attendance today" value={summary.data?.attendanceToday ?? '…'} icon={<ClipboardCheck size={20} />} color="emerald" />
        <StatCard title="Pending leave" value={summary.data?.pendingLeave ?? '…'} icon={<Check size={20} />} color="amber" />
        <StatCard title="Active contracts" value={summary.data?.activeContracts ?? '…'} icon={<FileText size={20} />} color="purple" />
      </div>

      <section className="grid gap-6 xl:grid-cols-3">
        <form className="space-y-3 rounded-xl border border-gray-200 bg-white p-4 dark:border-gray-700 dark:bg-gray-800"
          onSubmit={event => { event.preventDefault(); attendanceMutation.mutate(); }}>
          <h2 className="font-semibold">Record attendance</h2>
          <Select label="Employee" options={employeeOptions} placeholder="Select employee" value={attendanceEmployeeId} onChange={event => setAttendanceEmployeeId(event.target.value)} required />
          <Select label="Status" options={['PRESENT', 'ABSENT', 'REMOTE', 'HOLIDAY'].map(value => ({ value, label: value }))} value={attendanceStatus} onChange={event => setAttendanceStatus(event.target.value)} />
          <div className="grid grid-cols-2 gap-3">
            <Input label="Check in" type="time" value={checkIn} onChange={event => setCheckIn(event.target.value)} />
            <Input label="Check out" type="time" value={checkOut} onChange={event => setCheckOut(event.target.value)} />
          </div>
          <Button type="submit" disabled={!attendanceEmployeeId || attendanceMutation.isPending} loading={attendanceMutation.isPending}>Save attendance</Button>
        </form>

        <form className="space-y-3 rounded-xl border border-gray-200 bg-white p-4 dark:border-gray-700 dark:bg-gray-800"
          onSubmit={event => { event.preventDefault(); leaveMutation.mutate(); }}>
          <h2 className="font-semibold">Submit leave request</h2>
          <Select label="Employee" options={employeeOptions} placeholder="Select employee" value={leaveEmployeeId} onChange={event => setLeaveEmployeeId(event.target.value)} required />
          <Select label="Leave type" options={['ANNUAL', 'SICK', 'MATERNITY', 'PATERNITY', 'UNPAID', 'OTHER'].map(value => ({ value, label: value }))} value={leaveType} onChange={event => setLeaveType(event.target.value)} />
          <div className="grid grid-cols-2 gap-3">
            <Input label="Start date" type="date" value={leaveStart} onChange={event => setLeaveStart(event.target.value)} required />
            <Input label="End date" type="date" value={leaveEnd} onChange={event => setLeaveEnd(event.target.value)} required />
          </div>
          <Input label="Reason" value={leaveReason} onChange={event => setLeaveReason(event.target.value)} />
          <Button type="submit" disabled={!leaveEmployeeId || leaveMutation.isPending} loading={leaveMutation.isPending}>Submit request</Button>
        </form>

        <form className="space-y-3 rounded-xl border border-gray-200 bg-white p-4 dark:border-gray-700 dark:bg-gray-800"
          onSubmit={event => { event.preventDefault(); contractMutation.mutate(); }}>
          <h2 className="font-semibold">Record employment contract</h2>
          <Select label="Employee" options={employeeOptions} placeholder="Select employee" value={contractEmployeeId} onChange={event => setContractEmployeeId(event.target.value)} required />
          <Select label="Contract type" options={['PERMANENT', 'FIXED_TERM', 'PROBATION', 'CASUAL'].map(value => ({ value, label: value }))} value={contractType} onChange={event => setContractType(event.target.value)} />
          <Input label="Start date" type="date" value={contractStart} onChange={event => setContractStart(event.target.value)} required />
          <Button type="submit" disabled={!contractEmployeeId || contractMutation.isPending} loading={contractMutation.isPending}>Save contract</Button>
        </form>
      </section>

      <section className="space-y-3">
        <h2 className="font-semibold">Attendance records</h2>
        <DataTable columns={attendanceColumns} data={attendance.data ?? []} loading={attendance.isLoading} searchable emptyTitle="No attendance records" />
      </section>
      <section className="space-y-3">
        <h2 className="font-semibold">Leave requests</h2>
        <DataTable columns={leaveColumns} data={leaves.data ?? []} loading={leaves.isLoading}
          actions={row => row.status === 'PENDING' ? (
            <div className="flex justify-end gap-2">
              <Button size="sm" onClick={() => reviewMutation.mutate({ id: row.id, decision: 'approve' })} disabled={reviewMutation.isPending}>Approve</Button>
              <Button size="sm" variant="outline" onClick={() => reviewMutation.mutate({ id: row.id, decision: 'reject' })} disabled={reviewMutation.isPending}>Reject</Button>
            </div>
          ) : null}
          emptyTitle="No leave requests" />
      </section>
      <section className="space-y-3">
        <h2 className="font-semibold">Employment contracts</h2>
        <DataTable columns={contractColumns} data={contracts.data ?? []} loading={contracts.isLoading} searchable emptyTitle="No employment contracts" />
      </section>
    </div>
  );
}
