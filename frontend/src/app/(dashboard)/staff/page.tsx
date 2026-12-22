'use client';

import React, { useEffect, useMemo, useState } from 'react';
import {
  Eye,
  KeyRound,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  ShieldCheck,
  Trash2,
  UserCheck,
  UserX,
  Users,
  X,
  RotateCcw,
  Check,
} from 'lucide-react';
import Badge from '@/components/ui/Badge';
import Button from '@/components/ui/Button';
import { Card, CardContent } from '@/components/ui/Card';
import ConfirmDialog from '@/components/ui/ConfirmDialog';
import Input from '@/components/ui/Input';
import Modal from '@/components/ui/Modal';
import PageHeader from '@/components/ui/PageHeader';
import Select from '@/components/ui/Select';
import Textarea from '@/components/ui/Textarea';
import StatCard from '@/components/ui/StatCard';
import { useToast } from '@/components/ui/ToastProvider';
import { useAuth } from '@/lib/auth/AuthProvider';
import { usersApi } from '@/lib/api/usersApi';
import apiClient from '@/lib/api/apiClient';
import { useLocale, getDisplayLabel } from '@/i18n';

interface BranchOption {
  id: string;
  code: string;
  name: string;
  active: boolean;
}

type StaffStatus = 'ACTIVE' | 'INACTIVE';

interface StaffMember {
  id: number;
  username: string;
  firstName: string;
  lastName: string;
  fullName: string;
  email: string;
  phone?: string;
  gender?: string;
  dateOfBirth?: string;
  address?: string;
  profilePhotoUrl?: string;
  employeeId?: string;
  jobTitle?: string;
  department?: string;
  branchId?: string;
  branch?: string;
  warehouse?: string;
  dateJoined?: string;
  role: string;
  permissions?: string[];
  status: StaffStatus;
  passwordResetRequired?: boolean;
  lastLoginAt?: string;
  createdAt?: string;
}

/**
 * Every role, with what the current user is allowed to assign it.
 *
 * This list used to be a flat constant offering "Manager" to anyone who reached
 * the page, which is both wrong for a Manager (who may not create one) and
 * silently empty for an existing Super Admin row being edited — its role had no
 * matching <option>, so the select rendered blank.
 *
 * The backend enforces the real rule (`RoleGrantPolicy`): this is presentation
 * only. Filtering here is for usability, not security.
 */
const ALL_ROLE_VALUES = [
  'MANAGER',
  'SUPERVISOR',
  'CASHIER',
  'INVENTORY_STAFF',
  'ACCOUNTANT',
  'HR',
  'MANUFACTURING',
] as const;

/** Roles the given role may hand out, mirroring the backend's assignable set. */
const ASSIGNABLE_BY_ROLE: Record<string, string[]> = {
  SUPER_ADMIN: ['MANAGER', 'SUPERVISOR', 'CASHIER', 'INVENTORY_STAFF', 'ACCOUNTANT', 'HR', 'MANUFACTURING'],
  MANAGER: ['SUPERVISOR', 'CASHIER', 'INVENTORY_STAFF', 'HR', 'MANUFACTURING'],
};

function assignableRolesFor(role: string | undefined): string[] {
  // A Super Admin holds every permission, so hasPermission cannot express this;
  // role is the right key here because assignment is a role-level decision.
  return ASSIGNABLE_BY_ROLE[role ?? ''] ?? [];
}

const emptyForm = {
  firstName: '',
  lastName: '',
  gender: '',
  dateOfBirth: '',
  phone: '',
  email: '',
  address: '',
  profilePhotoUrl: '',
  employeeId: '',
  jobTitle: '',
  department: '',
  roleName: 'CASHIER',  // replaced on openCreate with an assignable role
  dateJoined: new Date().toISOString().slice(0, 10),
  branchId: '',
  branch: '',
  warehouse: '',
  username: '',
  password: '',
  status: 'ACTIVE',
};

const labelize = (value?: string) => value ? value.replaceAll('_', ' ') : '-';

export default function StaffManagementPage() {
  const { hasPermission, user } = useAuth();
  const { toast } = useToast();
  const { t, formatDate: formatLocaleDate, formatNumber } = useLocale();
  const formatDate = (value?: string) => value ? formatLocaleDate(value) : '-';
  const formatDateTime = (value?: string) => value ? formatLocaleDate(value, { dateStyle: 'medium', timeStyle: 'short' }) : t('humanResources.never');
  const allRoles = useMemo(
    () => ALL_ROLE_VALUES.map(value => ({ label: getDisplayLabel(value, t), value })),
    [t],
  );
  const sortOptions = useMemo(
    () => [
      { label: t('humanResources.sortName'), value: 'firstName,asc' },
      { label: t('humanResources.sortDateJoined'), value: 'dateJoined,desc' },
      { label: t('humanResources.sortLastLogin'), value: 'lastLoginAt,desc' },
      { label: t('common.status'), value: 'status,asc' },
    ],
    [t],
  );
  const [staff, setStaff] = useState<StaffMember[]>([]);
  const [branchOptions, setBranchOptions] = useState<BranchOption[]>([]);
  const [stats, setStats] = useState<Record<string, number>>({});
  const [loading, setLoading] = useState(true);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [filters, setFilters] = useState({ search: '', role: '', department: '', branch: '', warehouse: '', status: '', sort: 'firstName,asc' });
  const [form, setForm] = useState(emptyForm);
  const [editing, setEditing] = useState<StaffMember | null>(null);
  const [viewing, setViewing] = useState<StaffMember | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [confirm, setConfirm] = useState<{ title: string; message: string; label: string; action: () => Promise<void> } | null>(null);
  const [resetting, setResetting] = useState<StaffMember | null>(null);
  const [temporaryPassword, setTemporaryPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);

  // Access Permissions editor state
  const [allPermissions, setAllPermissions] = useState<string[]>([]);
  const [editingPermissions, setEditingPermissions] = useState(false);
  const [draftPermissions, setDraftPermissions] = useState<string[]>([]);
  const [permSearch, setPermSearch] = useState('');
  const [permToAdd, setPermToAdd] = useState('');
  const [permSaving, setPermSaving] = useState(false);

  const canManage = hasPermission('USER_CREATE') || hasPermission('STAFF_CREATE');
  const canUpdate = hasPermission('USER_UPDATE') || hasPermission('STAFF_UPDATE');
  const canRemove = hasPermission('USER_DEACTIVATE') || hasPermission('STAFF_DELETE');

  /**
   * Whether this user may act on that particular row.
   *
   * <p>A Manager cannot administer another Manager, so the button is not
   * offered: RoleGrantPolicy would refuse the call, and an action that always
   * fails is worse than one that is simply absent. Super Admin may act on
   * anyone, which is why the check is on the viewer's role rather than the
   * target's alone.
   */
  const mayTouch = (member: StaffMember) => {
    if (member.role === 'SUPER_ADMIN') return user?.role === 'SUPER_ADMIN';
    if (member.role === 'MANAGER') return user?.role === 'SUPER_ADMIN';
    return true;
  };

  // Options for the create form: only what this user may assign.
  const assignableRoles = assignableRolesFor(user?.role);
  const assignableOptions = allRoles.filter(r => assignableRoles.includes(r.value));

  // When editing, the row's existing role must appear even if it is above this
  // user's level — otherwise the select renders blank for a Super Admin and
  // saving would silently try to demote them.
  const roleOptions = editing
    ? allRoles
    : assignableOptions;

  const departments = useMemo(() => [...new Set(staff.map(item => item.department).filter(Boolean))] as string[], [staff]);
  const branches = useMemo(() => [...new Set(staff.map(item => item.branch).filter(Boolean))] as string[], [staff]);
  const warehouses = useMemo(() => [...new Set(staff.map(item => item.warehouse).filter(Boolean))] as string[], [staff]);

  const loadStaff = async () => {
    if (!hasPermission('USER_READ') && !hasPermission('STAFF_VIEW')) {
      setLoading(false);
      return;
    }
    setLoading(true);
    try {
      const [listResponse, statsResponse] = await Promise.all([
        usersApi.listStaff({ ...filters, page, size: 10 }),
        usersApi.staffStats(),
      ]);
      setStaff(listResponse.data?.content || []);
      setTotalPages(listResponse.data?.totalPages || 1);
      setStats(statsResponse.data || {});
    } catch (error: any) {
      toast('error', error.response?.data?.message || 'Failed to load staff members.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadStaff();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, filters]);

  useEffect(() => {
    if (!hasPermission('SETTINGS_VIEW') && user?.role !== 'SUPER_ADMIN') return;
    let mounted = true;
    void apiClient.get<BranchOption[]>('/organizations/branches').then(({ data }) => {
      if (mounted && Array.isArray(data)) {
        setBranchOptions(data.filter((b) => b.active));
      }
    }).catch(() => {
      if (mounted) setBranchOptions([]);
    });
    return () => { mounted = false; };
  }, [hasPermission, user?.role]);

  const updateFilter = (name: string, value: string) => {
    setPage(0);
    setFilters(prev => ({ ...prev, [name]: value }));
  };

  const openCreate = () => {
    setEditing(null);
    // Default to a role this user may actually assign, rather than a hardcoded
    // 'CASHIER' that is not in the option list for every caller.
    setForm({ ...emptyForm, roleName: assignableRoles[0] ?? emptyForm.roleName });
    setModalOpen(true);
  };

  const openEdit = (member: StaffMember) => {
    setEditing(member);
    setForm({
      firstName: member.firstName || '',
      lastName: member.lastName || '',
      gender: member.gender || '',
      dateOfBirth: member.dateOfBirth || '',
      phone: member.phone || '',
      email: member.email || '',
      address: member.address || '',
      profilePhotoUrl: member.profilePhotoUrl || '',
      employeeId: member.employeeId || '',
      jobTitle: member.jobTitle || '',
      department: member.department || '',
      roleName: member.role || 'CASHIER',
      dateJoined: member.dateJoined || '',
      branchId: member.branchId || '',
      branch: member.branch || '',
      warehouse: member.warehouse || '',
      username: member.username || '',
      password: '',
      status: member.status || 'ACTIVE',
    });
    setModalOpen(true);
  };

  const validate = () => {
    const required = ['firstName', 'lastName', 'email', 'phone', 'employeeId', 'roleName', 'dateJoined'];
    if (!editing) required.push('password');
    if (required.some(key => !form[key as keyof typeof form])) return 'Please fill in all required fields.';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email)) return 'Please enter a valid email address.';
    if (!/^[+()0-9\s-]{7,20}$/.test(form.phone)) return 'Please enter a valid phone number.';
    if (!editing && form.password.length < 8) return 'Temporary password must be at least 8 characters.';
    return '';
  };

  const submitForm = async (event: React.FormEvent) => {
    event.preventDefault();
    const validationError = validate();
    if (validationError) {
      toast('error', validationError);
      return;
    }
    if (editing && editing.role !== form.roleName && !window.confirm("Are you sure you want to change this user's role? Their system permissions will be updated.")) {
      return;
    }
    setSubmitting(true);
    try {
      const payload = { ...form, username: form.username || form.email };
      if (editing) {
        const { password, ...updatePayload } = payload;
        await usersApi.update(editing.id, updatePayload);
        toast('success', editing.role !== form.roleName ? 'Role updated successfully.' : 'Staff information updated successfully.');
      } else {
        await usersApi.create(payload);
        toast('success', 'Staff member created successfully.');
      }
      setModalOpen(false);
      loadStaff();
    } catch (error: any) {
      toast('error', error.response?.data?.message || 'Unable to save staff member.');
    } finally {
      setSubmitting(false);
    }
  };

  const statusAction = (member: StaffMember) => {
    const nextActive = member.status !== 'ACTIVE';
    setConfirm({
      title: nextActive ? 'Activate Staff Account' : 'Deactivate Staff Account',
      message: nextActive
        ? `Reactivate ${member.fullName}'s account and allow login again.`
        : `Deactivate ${member.fullName}'s account. Historical sales, inventory transactions, and audit records remain intact.`,
      label: nextActive ? 'Activate' : 'Deactivate',
      action: async () => {
        if (nextActive) {
          await usersApi.activate(member.id);
          toast('success', 'Staff account activated successfully.');
        } else {
          await usersApi.deactivate(member.id);
          toast('success', 'Staff account deactivated successfully.');
        }
        loadStaff();
      },
    });
  };

  const removeAction = (member: StaffMember) => {
    setConfirm({
      title: t('humanResources.removeStaffMember'),
      message: `Are you sure you want to remove ${member.fullName}? This soft-removes the staff account but keeps historical transactions and audit records.`,
      label: t('manufacturing.remove'),
      action: async () => {
        await usersApi.remove(member.id);
        toast('success', 'Staff member removed successfully.');
        loadStaff();
      },
    });
  };

  const resetPassword = async () => {
    if (!resetting || temporaryPassword.length < 8) {
      toast('error', 'Temporary password must be at least 8 characters.');
      return;
    }
    setSubmitting(true);
    try {
      await usersApi.resetPassword(resetting.id, temporaryPassword);
      toast('success', 'Staff password reset successfully.');
      setResetting(null);
      setTemporaryPassword('');
    } catch (error: any) {
      toast('error', error.response?.data?.message || 'Unable to reset password.');
    } finally {
      setSubmitting(false);
    }
  };

  useEffect(() => {
    if (viewing) {
      setEditingPermissions(false);
      setPermSearch('');
      setPermToAdd('');
      if (canUpdate && allPermissions.length === 0) {
        usersApi.listPermissions()
          .then(res => setAllPermissions(res.data || []))
          .catch(() => {});
      }
    }
  }, [viewing?.id, canUpdate]);

  const applyUpdatedMember = (updated: StaffMember) => {
    setViewing(updated);
    setStaff(prev => prev.map(m => (m.id === updated.id ? updated : m)));
  };

  const handleAddPermission = async () => {
    if (!viewing || !permToAdd) return;
    setPermSaving(true);
    try {
      const res = await usersApi.addPermission(viewing.id, permToAdd);
      applyUpdatedMember(res.data);
      setPermToAdd('');
      toast('success', `Added permission ${permToAdd}.`);
    } catch (error: any) {
      toast('error', error.response?.data?.message || 'Unable to add permission.');
    } finally {
      setPermSaving(false);
    }
  };

  const handleRemovePermission = async (permission: string) => {
    if (!viewing) return;
    setPermSaving(true);
    try {
      const res = await usersApi.removePermission(viewing.id, permission);
      applyUpdatedMember(res.data);
      toast('success', `Removed permission ${permission}.`);
    } catch (error: any) {
      toast('error', error.response?.data?.message || 'Unable to remove permission.');
    } finally {
      setPermSaving(false);
    }
  };

  const handleSavePermissions = async () => {
    if (!viewing) return;
    setPermSaving(true);
    try {
      const res = await usersApi.updatePermissions(viewing.id, draftPermissions);
      applyUpdatedMember(res.data);
      setEditingPermissions(false);
      toast('success', 'Access permissions updated successfully.');
    } catch (error: any) {
      toast('error', error.response?.data?.message || 'Unable to update permissions.');
    } finally {
      setPermSaving(false);
    }
  };

  const handleResetPermissions = async () => {
    if (!viewing) return;
    setPermSaving(true);
    try {
      const res = await usersApi.resetPermissions(viewing.id);
      applyUpdatedMember(res.data);
      setEditingPermissions(false);
      toast('success', 'Access permissions reset to role defaults.');
    } catch (error: any) {
      toast('error', error.response?.data?.message || 'Unable to reset permissions.');
    } finally {
      setPermSaving(false);
    }
  };

  if (!hasPermission('USER_READ') && !hasPermission('STAFF_VIEW')) {
    return <div className="p-8 text-red-500 font-medium">{t('humanResources.accessDeniedStaffManagementRequires')}</div>;
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('humanResources.staff')}
        subtitle={t('humanResources.manageStaffMembersRolesAccess')}
        actions={
          <>
            <Button variant="outline" size="sm" onClick={loadStaff}>
              <RefreshCw size={14} /> {t('accounting.refresh')} </Button>
            {canManage && (
              <Button onClick={openCreate}>
                <Plus size={16} /> {t('humanResources.addStaffMember')} </Button>
            )}
          </>
        }
      />

      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-7 gap-4">
        <StatCard title={t('humanResources.totalStaff')} value={stats.totalStaff || 0} icon={<Users size={18} />} />
        <StatCard title={t('humanResources.activeStaff')} value={stats.activeStaff || 0} icon={<UserCheck size={18} />} color="emerald" />
        <StatCard title={t('humanResources.inactiveStaff')} value={stats.inactiveStaff || 0} icon={<UserX size={18} />} color="red" />
        <StatCard title={t('humanResources.managers')} value={stats.managers || 0} icon={<ShieldCheck size={18} />} color="amber" />
        <StatCard title={t('humanResources.supervisors')} value={stats.supervisors || 0} icon={<ShieldCheck size={18} />} color="blue" />
        <StatCard title={t('humanResources.cashiers')} value={stats.cashiers || 0} icon={<Users size={18} />} color="purple" />
        <StatCard title={t('common.roleInventoryStaff')} value={stats.inventoryStaff || 0} icon={<Users size={18} />} color="emerald" />
      </div>

      <Card>
        <CardContent className="p-5 space-y-4">
          <div className="grid grid-cols-1 md:grid-cols-3 xl:grid-cols-6 gap-3">
            <Input placeholder={t('humanResources.searchNameIdEmailPhone')} value={filters.search} onChange={e => updateFilter('search', e.target.value)} leftIcon={<Search size={16} />} />
            <Select placeholder={t('humanResources.allRoles')} value={filters.role} onChange={e => updateFilter('role', e.target.value)} options={roleOptions} />
            <Select placeholder={t('humanResources.allDepartments')} value={filters.department} onChange={e => updateFilter('department', e.target.value)} options={departments.map(value => ({ label: value, value }))} />
            <Select placeholder={t('humanResources.allBranches')} value={filters.branch} onChange={e => updateFilter('branch', e.target.value)} options={branches.map(value => ({ label: value, value }))} />
            <Select placeholder={t('inventory.allWarehouses')} value={filters.warehouse} onChange={e => updateFilter('warehouse', e.target.value)} options={warehouses.map(value => ({ label: value, value }))} />
            <Select value={filters.sort} onChange={e => updateFilter('sort', e.target.value)} options={sortOptions} />
          </div>
          <div className="flex flex-wrap gap-2">
            <Button variant={filters.status === '' ? 'primary' : 'outline'} size="sm" onClick={() => updateFilter('status', '')}>{t('common.all')}</Button>
            <Button variant={filters.status === 'ACTIVE' ? 'primary' : 'outline'} size="sm" onClick={() => updateFilter('status', 'ACTIVE')}>{t('common.active')}</Button>
            <Button variant={filters.status === 'INACTIVE' ? 'primary' : 'outline'} size="sm" onClick={() => updateFilter('status', 'INACTIVE')}>{t('common.inactive')}</Button>
          </div>

          <div className="overflow-x-auto rounded-xl border border-gray-200 dark:border-gray-700">
            <table className="w-full text-sm">
              <thead className="bg-gray-50 dark:bg-gray-800/60 border-b border-gray-200 dark:border-gray-700">
                <tr>
                  {['Staff Name', 'Employee ID', 'Email', 'Phone', 'Role', 'Department', 'Status', 'Date Joined', 'Last Login', 'Actions'].map(header => (
                    <th key={header} className="px-4 py-3 text-left text-xs font-semibold text-gray-500 dark:text-gray-500 uppercase tracking-wider whitespace-nowrap">{header}</th>
                  ))}
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100 dark:divide-gray-700/50">
                {loading ? (
                  <tr><td className="px-4 py-8 text-center text-gray-500" colSpan={10}>{t('humanResources.loadingStaffMembers')}</td></tr>
                ) : staff.length === 0 ? (
                  <tr><td className="px-4 py-8 text-center text-gray-500" colSpan={10}>{t('humanResources.noStaffMembersFound')}</td></tr>
                ) : staff.map(member => (
                  <tr key={member.id} className="bg-white dark:bg-gray-800 hover:bg-gray-50 dark:hover:bg-gray-700/40">
                    <td className="px-4 py-3 whitespace-nowrap">
                      <div className="font-medium text-gray-900 dark:text-white">{member.fullName}</div>
                      <div className="text-xs text-gray-500">{member.jobTitle || member.username}</div>
                    </td>
                    <td className="px-4 py-3 whitespace-nowrap font-mono text-gray-700 dark:text-gray-300">{member.employeeId || '-'}</td>
                    <td className="px-4 py-3 whitespace-nowrap text-gray-700 dark:text-gray-300">{member.email}</td>
                    <td className="px-4 py-3 whitespace-nowrap text-gray-700 dark:text-gray-300">{member.phone || '-'}</td>
                    <td className="px-4 py-3 whitespace-nowrap"><Badge variant={member.role === 'SUPER_ADMIN' ? 'warning' : 'info'}>{labelize(member.role)}</Badge></td>
                    <td className="px-4 py-3 whitespace-nowrap text-gray-700 dark:text-gray-300">{member.department || '-'}</td>
                    <td className="px-4 py-3 whitespace-nowrap"><Badge variant={member.status === 'ACTIVE' ? 'success' : 'default'}>{member.status}</Badge></td>
                    <td className="px-4 py-3 whitespace-nowrap text-gray-700 dark:text-gray-300">{formatDate(member.dateJoined || '')}</td>
                    <td className="px-4 py-3 whitespace-nowrap text-gray-700 dark:text-gray-300">{formatDateTime(member.lastLoginAt)}</td>
                    <td className="px-4 py-3 whitespace-nowrap">
                      <div className="flex items-center gap-1">
                        <Button variant="ghost" size="sm" onClick={() => setViewing(member)} title={t('humanResources.viewStaffDetails')}><Eye size={15} /></Button>
                        {canUpdate && mayTouch(member) && <Button variant="ghost" size="sm" onClick={() => openEdit(member)} title={t('humanResources.editStaff')}><Pencil size={15} /></Button>}
                        {canUpdate && mayTouch(member) && <Button variant="ghost" size="sm" onClick={() => statusAction(member)} title={t('humanResources.activateOrDeactivate')}>{member.status === 'ACTIVE' ? <UserX size={15} /> : <UserCheck size={15} />}</Button>}
                        {canUpdate && <Button variant="ghost" size="sm" onClick={() => setResetting(member)} title={t('humanResources.resetPassword')}><KeyRound size={15} /></Button>}
                        {canRemove && mayTouch(member) && member.id !== user?.id && <Button variant="ghost" size="sm" onClick={() => removeAction(member)} title={t('humanResources.removeStaff')}><Trash2 size={15} className="text-red-500" /></Button>}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="flex items-center justify-between text-sm text-gray-500">
            <span>{t('intelligence.page')} {page + 1} {t('purchases.of')} {totalPages}</span>
            <div className="flex gap-2">
              <Button variant="outline" size="sm" disabled={page === 0} onClick={() => setPage(prev => Math.max(0, prev - 1))}>{t('intelligence.previous')}</Button>
              <Button variant="outline" size="sm" disabled={page + 1 >= totalPages} onClick={() => setPage(prev => prev + 1)}>{t('intelligence.next')}</Button>
            </div>
          </div>
        </CardContent>
      </Card>

      <Modal open={modalOpen} onClose={() => setModalOpen(false)} title={editing ? 'Edit Staff Member' : 'Add Staff Member'} size="xl" className="max-h-[90vh] overflow-y-auto">
        <form onSubmit={submitForm} className="space-y-6">
          <section className="space-y-3">
            <h3 className="text-sm font-semibold text-gray-900 dark:text-gray-100">{t('humanResources.personalInformation')}</h3>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              <Input label={t('humanResources.firstName')} value={form.firstName} onChange={e => setForm({ ...form, firstName: e.target.value })} />
              <Input label={t('humanResources.lastName')} value={form.lastName} onChange={e => setForm({ ...form, lastName: e.target.value })} />
              <Select label={t('humanResources.gender')} placeholder={t('humanResources.selectGender')} value={form.gender} onChange={e => setForm({ ...form, gender: e.target.value })} options={[{ label: t('humanResources.female'), value: 'Female' }, { label: t('humanResources.male'), value: 'Male' }]} />
              <Input label={t('humanResources.dateOfBirth')} type="date" value={form.dateOfBirth} onChange={e => setForm({ ...form, dateOfBirth: e.target.value })} />
              <Input label={t('humanResources.phoneNumber')} value={form.phone} onChange={e => setForm({ ...form, phone: e.target.value })} />
              <Input label={t('humanResources.email')} type="email" value={form.email} onChange={e => setForm({ ...form, email: e.target.value })} />
              <Input label={t('humanResources.profilePhotoUrl')} value={form.profilePhotoUrl} onChange={e => setForm({ ...form, profilePhotoUrl: e.target.value })} />
              <Textarea label={t('CRM.address')} value={form.address} onChange={e => setForm({ ...form, address: e.target.value })} />
            </div>
          </section>

          <section className="space-y-3">
            <h3 className="text-sm font-semibold text-gray-900 dark:text-gray-100">{t('humanResources.employmentInformation')}</h3>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              <Input label={t('humanResources.employeeId2')} value={form.employeeId} onChange={e => setForm({ ...form, employeeId: e.target.value })} />
              <Input label={t('humanResources.jobTitle')} value={form.jobTitle} onChange={e => setForm({ ...form, jobTitle: e.target.value })} />
              <Input label={t('payroll.department')} value={form.department} onChange={e => setForm({ ...form, department: e.target.value })} />
              <Select
              label={t('humanResources.role')}
              value={form.roleName}
              onChange={e => setForm({ ...form, roleName: e.target.value })}
              options={roleOptions}
            />
              <Input label={t('humanResources.dateJoined')} type="date" value={form.dateJoined} onChange={e => setForm({ ...form, dateJoined: e.target.value })} />
              {branchOptions.length > 0 ? (
                <Select
                  label={t('navigation.branch')}
                  placeholder={t('humanResources.selectBranch')}
                  value={form.branchId}
                  onChange={e => {
                    const selected = branchOptions.find(b => b.id === e.target.value);
                    setForm({ ...form, branchId: e.target.value, branch: selected?.name || '' });
                  }}
                  options={branchOptions.map(b => ({ label: `${b.name} (${b.code})`, value: b.id }))}
                />
              ) : (
                <Input label={t('navigation.branch')} value={form.branch} onChange={e => setForm({ ...form, branch: e.target.value })} />
              )}
              <Input label={t('inventory.warehouse')} value={form.warehouse} onChange={e => setForm({ ...form, warehouse: e.target.value })} />
            </div>
          </section>

          <section className="space-y-3">
            <h3 className="text-sm font-semibold text-gray-900 dark:text-gray-100">{t('humanResources.accountInformation')}</h3>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              <Input label={t('humanResources.usernameOrEmail')} value={form.username} onChange={e => setForm({ ...form, username: e.target.value })} />
              {!editing && <Input label={t('humanResources.temporaryPassword')} type="password" value={form.password} onChange={e => setForm({ ...form, password: e.target.value })} />}
              <Select label={t('humanResources.accountStatus')} value={form.status} onChange={e => setForm({ ...form, status: e.target.value })} options={[{ label: t('common.active'), value: 'ACTIVE' }, { label: t('common.inactive'), value: 'INACTIVE' }]} />
            </div>
          </section>

          <div className="flex justify-end gap-3 pt-4 border-t border-gray-100 dark:border-gray-700">
            <Button type="button" variant="outline" onClick={() => setModalOpen(false)}>{t('common.cancel')}</Button>
            <Button type="submit" loading={submitting}>{editing ? 'Save Staff Member' : 'Create Staff Member'}</Button>
          </div>
        </form>
      </Modal>

      <Modal open={!!viewing} onClose={() => setViewing(null)} title={t('humanResources.staffDetails')} size="xl">
        {viewing && (
          <div className="space-y-5 text-sm">
            <div className="flex items-center gap-4">
              <div className="h-14 w-14 rounded-full bg-blue-600 text-white flex items-center justify-center text-lg font-bold">{viewing.fullName?.[0]}</div>
              <div>
                <h3 className="text-lg font-semibold text-gray-900 dark:text-white">{viewing.fullName}</h3>
                <p className="text-gray-500">{viewing.employeeId || '-'} - {labelize(viewing.role)}</p>
              </div>
            </div>
            <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
              <Detail title={t('humanResources.personalInformation')} items={[['Phone', viewing.phone], ['Email', viewing.email], ['Gender', viewing.gender], ['Address', viewing.address]]} />
              <Detail title={t('humanResources.employment')} items={[['Job Title', viewing.jobTitle], ['Department', viewing.department], ['Branch', viewing.branch], ['Warehouse', viewing.warehouse], ['Date Joined', formatDate(viewing.dateJoined || '')]]} />
              <Detail title={t('humanResources.account')} items={[['Status', viewing.status], ['Username', viewing.username], ['Last Login', formatDateTime(viewing.lastLoginAt)], ['Created', formatDateTime(viewing.createdAt)]]} />
            </div>
            <div>
              <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
                <h4 className="font-semibold text-gray-900 dark:text-gray-100">
                  {t('humanResources.accessPermissions')}{(viewing.permissions || []).length})
                </h4>
                {canUpdate && mayTouch(viewing) && (
                  <div className="flex items-center gap-2">
                    {!editingPermissions ? (
                      <>
                        <Button
                          variant="outline"
                          size="sm"
                          disabled={permSaving}
                          onClick={() => {
                            setDraftPermissions(viewing.permissions || []);
                            setPermSearch('');
                            setEditingPermissions(true);
                          }}
                        >
                          <Pencil size={13} /> {t('humanResources.editPermissions')} </Button>
                        <Button
                          variant="outline"
                          size="sm"
                          disabled={permSaving}
                          onClick={handleResetPermissions}
                        >
                          <RotateCcw size={13} /> {t('humanResources.resetToRoleDefaults')} </Button>
                      </>
                    ) : (
                      <>
                        <Button
                          variant="outline"
                          size="sm"
                          disabled={permSaving}
                          onClick={() => setEditingPermissions(false)}
                        >
                          {t('common.cancel')} </Button>
                        <Button
                          size="sm"
                          loading={permSaving}
                          onClick={handleSavePermissions}
                        >
                          <Check size={13} /> {t('humanResources.savePermissions')} </Button>
                      </>
                    )}
                  </div>
                )}
              </div>

              {!editingPermissions ? (
                <div className="space-y-3">
                  {canUpdate && mayTouch(viewing) && allPermissions.length > 0 && (
                    <div className="flex flex-wrap items-center gap-2">
                      <select
                        value={permToAdd}
                        onChange={e => setPermToAdd(e.target.value)}
                        disabled={permSaving}
                        className="flex-1 min-w-[220px] rounded-lg border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-800 px-3 py-1.5 text-sm text-gray-900 dark:text-gray-100"
                      >
                        <option value="">{t('humanResources.selectPermissionToAdd')}</option>
                        {allPermissions
                          .filter(p => !(viewing.permissions || []).includes(p))
                          .map(p => (
                            <option key={p} value={p}>{p}</option>
                          ))}
                      </select>
                      <Button
                        size="sm"
                        disabled={!permToAdd || permSaving}
                        loading={permSaving}
                        onClick={handleAddPermission}
                      >
                        <Plus size={14} /> {t('humanResources.addPermission')} </Button>
                    </div>
                  )}

                  <div className="flex flex-wrap gap-2">
                    {(viewing.permissions || []).length === 0 ? (
                      <span className="text-xs text-gray-500">{t('humanResources.noPermissionsAssignedToThis')}</span>
                    ) : (
                      (viewing.permissions || []).map(permission => (
                        <span
                          key={permission}
                          className="inline-flex items-center gap-1.5 rounded-full border border-gray-300 dark:border-gray-600 bg-gray-50 dark:bg-gray-800 px-2.5 py-1 text-xs font-medium text-gray-700 dark:text-gray-200"
                        >
                          <span>{permission}</span>
                          {canUpdate && mayTouch(viewing) && (
                            <button
                              type="button"
                              title={`Remove ${permission}`}
                              disabled={permSaving}
                              onClick={() => handleRemovePermission(permission)}
                              className="rounded-full p-0.5 text-gray-500 hover:bg-red-100 hover:text-red-600 dark:hover:bg-red-900/40 dark:hover:text-red-400 disabled:opacity-50"
                            >
                              <X size={12} />
                            </button>
                          )}
                        </span>
                      ))
                    )}
                  </div>
                </div>
              ) : (
                <div className="space-y-3 rounded-xl border border-gray-200 dark:border-gray-700 p-3 bg-gray-50/60 dark:bg-gray-900/40">
                  <div className="flex flex-wrap items-center gap-2">
                    <div className="relative flex-1 min-w-[200px]">
                      <Search size={14} className="absolute left-3 top-2.5 text-gray-500" />
                      <input
                        type="text"
                        placeholder={t('humanResources.filterPermissionsEGAccounting')}
                        value={permSearch}
                        onChange={e => setPermSearch(e.target.value)}
                        className="w-full rounded-lg border border-gray-300 dark:border-gray-600 bg-white dark:bg-gray-800 py-1.5 pl-8 pr-3 text-sm text-gray-900 dark:text-gray-100"
                      />
                    </div>
                    <Button
                      variant="outline"
                      size="sm"
                      type="button"
                      onClick={() => {
                        const visible = allPermissions.filter(p => p.toLowerCase().includes(permSearch.toLowerCase()));
                        setDraftPermissions(Array.from(new Set([...draftPermissions, ...visible])));
                      }}
                    >
                      {t('humanResources.selectVisible')} </Button>
                    <Button
                      variant="outline"
                      size="sm"
                      type="button"
                      onClick={() => setDraftPermissions([])}
                    >
                      {t('humanResources.clearAll')} </Button>
                  </div>

                  <div className="max-h-60 overflow-y-auto grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2 pr-1">
                    {allPermissions
                      .filter(p => p.toLowerCase().includes(permSearch.toLowerCase()))
                      .map(permission => {
                        const checked = draftPermissions.includes(permission);
                        return (
                          <label
                            key={permission}
                            className={`flex items-center gap-2 rounded-lg border px-2.5 py-1.5 text-xs cursor-pointer transition ${
                              checked
                                ? 'border-blue-400 bg-blue-50 text-blue-900 dark:border-blue-600 dark:bg-blue-950/40 dark:text-blue-200'
                                : 'border-gray-200 bg-white text-gray-700 dark:border-gray-700 dark:bg-gray-800 dark:text-gray-300'
                            }`}
                          >
                            <input
                              type="checkbox"
                              checked={checked}
                              onChange={() => {
                                setDraftPermissions(prev =>
                                  prev.includes(permission)
                                    ? prev.filter(p => p !== permission)
                                    : [...prev, permission]
                                );
                              }}
                              className="rounded text-blue-600"
                            />
                            <span className="truncate font-mono">{permission}</span>
                          </label>
                        );
                      })}
                  </div>
                  <p className="text-xs text-gray-500">
                    {draftPermissions.length} {t('humanResources.permissionSSelectedClickLdquo')} </p>
                </div>
              )}
            </div>
            <div>
              <h4 className="font-semibold text-gray-900 dark:text-gray-100 mb-2">{t('humanResources.activity')}</h4>
              <p className="text-gray-500">{t('humanResources.relevantSalesInventoryOperationsStock')}</p>
            </div>
          </div>
        )}
      </Modal>

      <Modal open={!!resetting} onClose={() => setResetting(null)} title={t('humanResources.resetStaffPassword')} size="sm">
        <div className="space-y-4">
          <p className="text-sm text-gray-500">{t('humanResources.generateOrEnterATemporary')} {resetting?.fullName}{t('humanResources.existingPasswordsAreNeverDisplayed')}</p>
          <Input label={t('humanResources.temporaryPassword2')} type="password" value={temporaryPassword} onChange={e => setTemporaryPassword(e.target.value)} />
          <div className="flex justify-end gap-3">
            <Button variant="outline" onClick={() => setTemporaryPassword(Math.random().toString(36).slice(2, 10) + 'A1!')}>{t('humanResources.generate')}</Button>
            <Button loading={submitting} onClick={resetPassword}>{t('humanResources.resetPassword2')}</Button>
          </div>
        </div>
      </Modal>

      <ConfirmDialog
        open={!!confirm}
        onClose={() => setConfirm(null)}
        title={confirm?.title}
        message={confirm?.message}
        confirmLabel={confirm?.label}
        onConfirm={async () => {
          if (!confirm) return;
          setSubmitting(true);
          try {
            await confirm.action();
            setConfirm(null);
          } catch (error: any) {
            toast('error', error.response?.data?.message || 'Action failed.');
          } finally {
            setSubmitting(false);
          }
        }}
        loading={submitting}
      />
    </div>
  );
}

function Detail({ title, items }: { title: string; items: [string, string | undefined][] }) {
  return (
    <div className="rounded-xl border border-gray-200 dark:border-gray-700 p-4">
      <h4 className="font-semibold text-gray-900 dark:text-gray-100 mb-3">{title}</h4>
      <div className="space-y-2">
        {items.map(([label, value]) => (
          <div key={label}>
            <div className="text-xs uppercase tracking-wider text-gray-500">{label}</div>
            <div className="text-gray-700 dark:text-gray-300">{value || '-'}</div>
          </div>
        ))}
      </div>
    </div>
  );
}
