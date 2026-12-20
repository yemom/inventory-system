'use client';
import { useLocale } from '@/i18n';

import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, Plus, X } from 'lucide-react';
import PageHeader from '@/components/ui/PageHeader';
import Button from '@/components/ui/Button';
import Input from '@/components/ui/Input';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import Modal from '@/components/ui/Modal';
import { useToast } from '@/components/ui/ToastProvider';
import { payrollApi } from '@/lib/api/payrollApi';
import { usersApi } from '@/lib/api/usersApi';
import { useAuth } from '@/lib/auth/AuthProvider';

const etb = (v: number | null | undefined) =>
  new Intl.NumberFormat('en-ET', { style: 'currency', currency: 'ETB', maximumFractionDigits: 2 }).format(v ?? 0);

interface ProfileForm {
  userId: string;
  basicSalary: string;
  effectiveFrom: string;
  pensionEligible: boolean;
  bankAccountMasked: string;
}

const INITIAL_FORM: ProfileForm = {
  userId: '',
  basicSalary: '',
  effectiveFrom: new Date().toISOString().slice(0, 10),
  pensionEligible: true,
  bankAccountMasked: '',
};

export default function PayrollProfilesPage() {
  const { t } = useLocale();
  const qc = useQueryClient();
  const { toast } = useToast();
  const { hasPermission } = useAuth();
  const canProcess = hasPermission('PAYROLL_PROCESS');

  const [showModal, setShowModal] = useState(false);
  const [form, setForm] = useState<ProfileForm>(INITIAL_FORM);

  const profiles = useQuery({
    queryKey: ['payroll-profiles'],
    queryFn: payrollApi.profiles,
    retry: 1,
  });

  // Load staff list so accountant can pick from a dropdown
  const staff = useQuery({
    queryKey: ['users-list-payroll'],
    queryFn: () => usersApi.list(0, 200, ''),
    retry: 1,
    enabled: showModal,
  });

  const save = useMutation({
    mutationFn: () =>
      payrollApi.saveProfile({
        userId: Number(form.userId),
        basicSalary: Number(form.basicSalary),
        effectiveFrom: form.effectiveFrom,
        pensionEligible: form.pensionEligible,
        bankAccountMasked: form.bankAccountMasked || undefined,
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['payroll-profiles'] });
      qc.invalidateQueries({ queryKey: ['payroll-dashboard'] });
      toast('success', 'Profile saved', 'Employee payroll profile has been recorded.');
      setForm(INITIAL_FORM);
      setShowModal(false);
    },
    onError: (err: unknown) => {
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message ?? String(err);
      toast('error', 'Save failed', msg);
    },
  });

  const f = (k: keyof ProfileForm, v: string | boolean) =>
    setForm(p => ({ ...p, [k]: v }));

  const staffList: { id: number; fullName: string; employeeId?: string }[] = (() => {
    const d = staff.data as { data?: { content?: unknown[] } } | undefined;
    const content = d?.data?.content;
    if (Array.isArray(content)) return content as { id: number; fullName: string; employeeId?: string }[];
    if (Array.isArray(staff.data)) return staff.data as { id: number; fullName: string; employeeId?: string }[];
    return [];
  })();

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('payroll.employeePayrollProfiles')}
        subtitle={t('payroll.salaryAndTaxProfileInformation')}
        actions={
          canProcess ? (
            <Button onClick={() => setShowModal(true)}>
              <Plus size={14} /> {t('payroll.addProfile')} </Button>
          ) : null
        }
      />

      <Card>
        <CardHeader>
          <h2 className="font-semibold">{t('payroll.activePayrollProfiles')}</h2>
        </CardHeader>
        <CardContent>
          {profiles.isLoading ? (
            <p className="text-sm text-gray-500">{t('payroll.loadingProfiles')}</p>
          ) : profiles.error ? (
            <div className="flex items-center gap-2 text-sm text-red-500">
              <AlertCircle size={16} />
              {t('payroll.unableToLoadProfilesBackend')} </div>
          ) : !profiles.data?.length ? (
            <div className="py-10 text-center">
              <p className="text-sm text-gray-500">{t('payroll.noPayrollProfilesConfiguredYet')}</p>
              {canProcess && (
                <Button className="mt-3" size="sm" onClick={() => setShowModal(true)}>
                  <Plus size={14} /> {t('payroll.addFirstProfile')} </Button>
              )}
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="border-b text-left text-xs text-gray-500">
                    <th className="p-3">{t('humanResources.employee')}</th>
                    <th className="p-3">{t('payroll.department')}</th>
                    <th className="p-3">{t('payroll.jobTitle')}</th>
                    <th className="p-3">{t('payroll.basicSalary')}</th>
                    <th className="p-3">{t('payroll.pensionEligible')}</th>
                    <th className="p-3">{t('payroll.effectiveFrom')}</th>
                    <th className="p-3">{t('common.status')}</th>
                  </tr>
                </thead>
                <tbody>
                  {profiles.data.map(p => (
                    <tr key={p.id} className="border-b hover:bg-gray-50 dark:hover:bg-gray-800/50">
                      <td className="p-3">
                        <p className="font-medium">{p.fullName}</p>
                        <p className="text-xs text-gray-500">{p.employeeId ?? 'No employee ID'}</p>
                      </td>
                      <td className="p-3">{p.department ?? '—'}</td>
                      <td className="p-3">{p.jobTitle ?? '—'}</td>
                      <td className="p-3 font-semibold">{etb(p.basicSalary)}</td>
                      <td className="p-3">
                        <span className={`rounded px-1.5 py-0.5 text-xs font-medium ${
                          p.pensionEligible
                            ? 'bg-emerald-100 text-emerald-700 dark:bg-emerald-900/40 dark:text-emerald-300'
                            : 'bg-gray-100 text-gray-500 dark:bg-gray-700'
                        }`}>
                          {p.pensionEligible ? 'Eligible' : 'Not eligible'}
                        </span>
                      </td>
                      <td className="p-3">{p.effectiveFrom}</td>
                      <td className="p-3">
                        <span className={`rounded px-1.5 py-0.5 text-xs font-medium ${
                          p.active
                            ? 'bg-blue-100 text-blue-700 dark:bg-blue-900/40 dark:text-blue-300'
                            : 'bg-gray-100 text-gray-500 dark:bg-gray-700'
                        }`}>
                          {p.active ? 'Active' : 'Inactive'}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>

      {/* Add profile modal */}
      <Modal open={showModal} onClose={() => setShowModal(false)} title={t('payroll.addPayrollProfile')} size="md">
        <div className="space-y-4 p-1">
          <p className="text-sm text-gray-500 dark:text-gray-500">
            {t('payroll.selectAStaffMemberAnd')} </p>

          <div>
            <label className="block text-xs font-medium text-gray-700 dark:text-gray-300 mb-1">
              {t('payroll.staffMember')} <span className="text-red-500">*</span>
            </label>
            <select
              required
              value={form.userId}
              onChange={e => f('userId', e.target.value)}
              className="w-full rounded-lg border border-gray-200 bg-gray-50 px-3 py-2 text-sm dark:border-gray-600 dark:bg-gray-700 dark:text-gray-100"
            >
              <option value="">{t('payroll.selectEmployee')}</option>
              {staffList.map(u => (
                <option key={u.id} value={u.id}>
                  {u.fullName}{u.employeeId ? ` (${u.employeeId})` : ''}
                </option>
              ))}
            </select>
            {staff.isLoading && showModal && (
              <p className="text-xs text-gray-500 mt-1">{t('payroll.loadingStaffList')}</p>
            )}
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-medium text-gray-700 dark:text-gray-300 mb-1">
                {t('payroll.basicSalaryEtbMonth')} <span className="text-red-500">*</span>
              </label>
              <Input
                type="number"
                min="0"
                step="0.01"
                placeholder={t('payroll.eG1500000')}
                value={form.basicSalary}
                onChange={e => f('basicSalary', e.target.value)}
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-gray-700 dark:text-gray-300 mb-1">
                {t('payroll.effectiveFrom')} <span className="text-red-500">*</span>
              </label>
              <Input
                type="date"
                value={form.effectiveFrom}
                onChange={e => f('effectiveFrom', e.target.value)}
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-gray-700 dark:text-gray-300 mb-1">
              {t('payroll.bankAccountMaskedOptional')} </label>
            <Input
              placeholder={t('payroll.eG4521')}
              value={form.bankAccountMasked}
              onChange={e => f('bankAccountMasked', e.target.value)}
            />
          </div>

          <label className="flex cursor-pointer items-center gap-2 text-sm text-gray-700 dark:text-gray-300">
            <input
              type="checkbox"
              checked={form.pensionEligible}
              onChange={e => f('pensionEligible', e.target.checked)}
              className="h-4 w-4 rounded text-blue-600"
            />
            {t('payroll.eligibleForPensionContribution7')} </label>

          {form.basicSalary && Number(form.basicSalary) > 0 && (
            <div className="rounded-lg border border-blue-200 bg-blue-50 p-3 text-xs dark:border-blue-800/40 dark:bg-blue-950/30">
              <p className="font-semibold text-blue-700 dark:text-blue-300 mb-1">{t('payroll.estimatedDeductionsIndicative')}</p>
              <div className="grid grid-cols-2 gap-1 text-gray-700 dark:text-gray-300">
                <span>{t('payroll.grossSalary')}</span>
                <span className="font-medium">{etb(Number(form.basicSalary))}</span>
                <span>{t('payroll.employeePension7')}</span>
                <span>{form.pensionEligible ? etb(Number(form.basicSalary) * 0.07) : 'Not applicable'}</span>
                <span>{t('payroll.employerPension11')}</span>
                <span>{form.pensionEligible ? etb(Number(form.basicSalary) * 0.11) : 'Not applicable'}</span>
              </div>
              <p className="mt-2 text-gray-500">{t('payroll.exactIncomeTaxIsCalculated')}</p>
            </div>
          )}

          <div className="flex gap-2 pt-2">
            <Button
              onClick={() => save.mutate()}
              disabled={save.isPending || !form.userId || !form.basicSalary || !form.effectiveFrom}
            >
              {save.isPending ? 'Saving…' : 'Save profile'}
            </Button>
            <Button variant="outline" onClick={() => { setShowModal(false); setForm(INITIAL_FORM); }}>
              <X size={14} /> {t('common.cancel')} </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
}
