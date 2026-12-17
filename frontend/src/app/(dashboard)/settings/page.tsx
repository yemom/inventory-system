'use client';
import React, { useCallback, useEffect, useState } from 'react';
import PageHeader from '@/components/ui/PageHeader';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import Input from '@/components/ui/Input';
import Button from '@/components/ui/Button';
import Select from '@/components/ui/Select';
import { useToast } from '@/components/ui/ToastProvider';
import { useAuth } from '@/lib/auth/AuthProvider';
import apiClient, { BRANCH_CHANGED_EVENT } from '@/lib/api/apiClient';
import { warehousesApi, Warehouse } from '@/lib/api/warehousesApi';
import LanguageSelector from '@/components/layout/LanguageSelector';
import { useLocale } from '@/i18n';

interface BranchRow {
  id: string;
  code: string;
  name: string;
  active: boolean;
  sellingEnabled?: boolean;
  defaultSellingWarehouseId?: number | null;
  defaultSellingWarehouseName?: string | null;
  defaultSellingWarehouseValid?: boolean;
}

const STORAGE_KEY = 'stockflow_display_settings';

type DisplaySettings = {
  companyName: string;
  taxId: string;
  address: string;
  phone: string;
  email: string;
};

const defaults = (): DisplaySettings => ({
  companyName: process.env.NEXT_PUBLIC_APP_NAME || 'StockFlow',
  taxId: '',
  address: '',
  phone: '',
  email: '',
});

function loadSettings(): DisplaySettings {
  if (typeof window === 'undefined') return defaults();
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return defaults();
    return { ...defaults(), ...JSON.parse(raw) };
  } catch {
    return defaults();
  }
}

export default function SettingsPage() {
  const { toast } = useToast();
  const { t } = useLocale();
  const { hasPermission, user } = useAuth();
  const canViewBranches = hasPermission('SETTINGS_VIEW') || user?.role === 'SUPER_ADMIN';
  const canManageBranches = hasPermission('SYSTEM_SETTINGS_MANAGE') || user?.role === 'SUPER_ADMIN';
  const [form, setForm] = useState<DisplaySettings>(defaults);
  const [loaded, setLoaded] = useState(false);
  const [branches, setBranches] = useState<BranchRow[]>([]);
  const [warehouses, setWarehouses] = useState<Warehouse[]>([]);
  const [savingBranchId, setSavingBranchId] = useState<string | null>(null);
  const [strictMakerChecker, setStrictMakerChecker] = useState<boolean>(false);
  const [savingSecurity, setSavingSecurity] = useState(false);

  const loadOrganizationSettings = useCallback(async () => {
    if (!canViewBranches) return;
    try {
      const [orgRes, branchRes, warehouseRows] = await Promise.all([
        apiClient.get<{ strictMakerChecker?: boolean }>('/organizations/current'),
        apiClient.get<BranchRow[]>('/organizations/branches'),
        warehousesApi.listAllBranches(),
      ]);
      setStrictMakerChecker(Boolean(orgRes.data?.strictMakerChecker));
      setBranches(Array.isArray(branchRes.data) ? branchRes.data : []);
      setWarehouses(Array.isArray(warehouseRows) ? warehouseRows : []);
    } catch {
      // Keep page functional even if user lacks warehouse/branch list permissions.
    }
  }, [canViewBranches]);

  useEffect(() => {
    setForm(loadSettings());
    setLoaded(true);
    void loadOrganizationSettings();
  }, [loadOrganizationSettings]);

  const handleDefaultWarehouseChange = async (branchId: string, warehouseIdValue: string) => {
    if (!warehouseIdValue) return;
    const warehouseId = Number(warehouseIdValue);
    if (!Number.isFinite(warehouseId)) return;
    setSavingBranchId(branchId);
    try {
      const { data } = await apiClient.put<BranchRow>(
        `/organizations/branches/${encodeURIComponent(branchId)}/default-selling-warehouse`,
        { warehouseId },
      );
      setBranches((prev) =>
        prev.map((branch) => (branch.id === branchId ? { ...branch, ...data } : branch)),
      );
      window.dispatchEvent(new CustomEvent(BRANCH_CHANGED_EVENT, { detail: { branchId } }));
      toast('success', 'Default selling warehouse updated');
    } catch (err: unknown) {
      const message = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', message || 'Failed to update default selling warehouse');
    } finally {
      setSavingBranchId(null);
    }
  };

  const handleToggleStrictMakerChecker = async () => {
    setSavingSecurity(true);
    try {
      const next = !strictMakerChecker;
      const { data } = await apiClient.put<{ strictMakerChecker?: boolean }>(
        '/organizations/current/maker-checker',
        { strictMakerChecker: next },
      );
      setStrictMakerChecker(Boolean(data?.strictMakerChecker ?? next));
      toast('success', `Strict Maker-Checker ${next ? 'enabled' : 'disabled'}`);
    } catch (err: unknown) {
      const message = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      toast('error', message || 'Failed to update security setting');
    } finally {
      setSavingSecurity(false);
    }
  };

  const handleSave = (e: React.FormEvent) => {
    e.preventDefault();
    localStorage.setItem(STORAGE_KEY, JSON.stringify(form));
    toast(
      'success',
      'Display preferences saved',
      'Stored in this browser only. No backend settings API is available yet.'
    );
  };

  return (
    <div className="max-w-4xl">
      <PageHeader title={t('settings.title')} subtitle="Display preferences (local only — no settings API)" />
      <div className="space-y-6">
        <Card>
          <CardHeader>
            <h3 className="font-semibold text-gray-800 dark:text-gray-200">{t('settings.language')}</h3>
          </CardHeader>
          <CardContent><LanguageSelector /></CardContent>
        </Card>
        <Card>
          <CardHeader>
            <h3 className="font-semibold text-gray-800 dark:text-gray-200">Business Profile</h3>
            <p className="text-xs text-gray-500 mt-1">
              Company name defaults from <code className="text-[11px]">NEXT_PUBLIC_APP_NAME</code>.
              Changes are saved to localStorage for display on this device — they are not written to the database.
            </p>
          </CardHeader>
          <CardContent>
            <form onSubmit={handleSave} className="space-y-4">
              <div className="grid grid-cols-2 gap-4">
                <Input
                  label="Company Name"
                  value={form.companyName}
                  onChange={e => setForm(f => ({ ...f, companyName: e.target.value }))}
                  disabled={!loaded}
                />
                <Input
                  label="Tax ID / TIN"
                  value={form.taxId}
                  onChange={e => setForm(f => ({ ...f, taxId: e.target.value }))}
                  disabled={!loaded}
                  placeholder="Optional"
                />
              </div>
              <Input
                label="Address"
                value={form.address}
                onChange={e => setForm(f => ({ ...f, address: e.target.value }))}
                disabled={!loaded}
                placeholder="Optional"
              />
              <div className="grid grid-cols-2 gap-4">
                <Input
                  label="Phone"
                  value={form.phone}
                  onChange={e => setForm(f => ({ ...f, phone: e.target.value }))}
                  disabled={!loaded}
                  placeholder="Optional"
                />
                <Input
                  label="Email"
                  type="email"
                  value={form.email}
                  onChange={e => setForm(f => ({ ...f, email: e.target.value }))}
                  disabled={!loaded}
                  placeholder="Optional"
                />
              </div>
              <div className="pt-2 flex items-center gap-3">
                <Button type="submit" disabled={!loaded}>Save to this browser</Button>
                <span className="text-xs text-gray-500">Not persisted to the server</span>
              </div>
            </form>
          </CardContent>
        </Card>

        {canViewBranches && (
          <Card>
            <CardHeader>
              <h3 className="font-semibold text-gray-800 dark:text-gray-200">
                Branches &amp; POS Default Selling Warehouse
              </h3>
              <p className="text-xs text-gray-500 mt-1">
                Configure which active warehouse fulfills POS sales for each branch. Staff assigned to a branch
                automatically sell from its configured default selling warehouse.
              </p>
            </CardHeader>
            <CardContent>
              {branches.length === 0 ? (
                <p className="text-sm text-gray-500">No branches configured.</p>
              ) : (
                <div className="space-y-4">
                  {branches.map((branch) => {
                    const candidates = warehouses.filter(
                      (w) =>
                        w.active &&
                        w.sellingEnabled !== false &&
                        !w.deleted &&
                        w.branchId === branch.id,
                    );
                    const configuredName =
                      branch.defaultSellingWarehouseName ??
                      candidates.find((w) => w.id === branch.defaultSellingWarehouseId)?.name ??
                      null;
                    return (
                      <div
                        key={branch.id}
                        className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 rounded-lg border border-gray-200 dark:border-gray-700 p-4"
                      >
                        <div>
                          <p className="font-medium text-gray-900 dark:text-gray-100">
                            {branch.name}{' '}
                            <span className="font-mono text-xs text-gray-500">({branch.code})</span>
                          </p>
                          <p className="text-xs text-gray-500">
                            {branch.active ? 'Active branch' : 'Inactive branch'}
                            {branch.sellingEnabled === false ? ' · Selling disabled' : ''}
                          </p>
                          <p
                            className={`mt-1 text-xs font-medium ${
                              branch.defaultSellingWarehouseId && branch.defaultSellingWarehouseValid !== false
                                ? 'text-emerald-600 dark:text-emerald-400'
                                : 'text-amber-600 dark:text-amber-400'
                            }`}
                          >
                            {branch.defaultSellingWarehouseId && branch.defaultSellingWarehouseValid !== false
                              ? `Default warehouse: ${configuredName ?? `#${branch.defaultSellingWarehouseId}`}`
                              : branch.defaultSellingWarehouseId
                                ? `Default warehouse #${branch.defaultSellingWarehouseId} is inactive or invalid — select a valid warehouse`
                                : 'No default selling warehouse configured'}
                          </p>
                        </div>
                        <div className="w-full sm:w-72">
                          <Select
                            label="Default Selling Warehouse"
                            placeholder={candidates.length > 0 ? 'Select warehouse' : 'No eligible warehouses for branch'}
                            value={branch.defaultSellingWarehouseId ? String(branch.defaultSellingWarehouseId) : ''}
                            disabled={!canManageBranches || savingBranchId === branch.id || candidates.length === 0}
                            onChange={(e) => void handleDefaultWarehouseChange(branch.id, e.target.value)}
                            options={candidates.map((w) => ({ label: w.name, value: String(w.id) }))}
                            hint={
                              candidates.length === 0
                                ? 'Create or assign an active selling-enabled warehouse to this branch first.'
                                : undefined
                            }
                          />
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </CardContent>
          </Card>
        )}

        {canViewBranches && (
          <Card>
            <CardHeader>
              <h3 className="font-semibold text-gray-800 dark:text-gray-200">
                Organization Security &amp; Maker-Checker
              </h3>
              <p className="text-xs text-gray-500 mt-1">
                When Strict Maker-Checker is enabled, even Super Admins cannot self-approve financial or
                operational submissions they created.
              </p>
            </CardHeader>
            <CardContent>
              <div className="flex items-center justify-between">
                <div>
                  <p className="text-sm font-medium text-gray-900 dark:text-gray-100">
                    Strict Maker-Checker Enforcement
                  </p>
                  <p className="text-xs text-gray-500">
                    Current status: {strictMakerChecker ? 'Enabled' : 'Standard (non-Super Admin enforced)'}
                  </p>
                </div>
                <Button
                  variant={strictMakerChecker ? 'secondary' : 'primary'}
                  disabled={!canManageBranches || savingSecurity}
                  onClick={() => void handleToggleStrictMakerChecker()}
                >
                  {strictMakerChecker ? 'Disable Strict Mode' : 'Enable Strict Mode'}
                </Button>
              </div>
            </CardContent>
          </Card>
        )}
      </div>
    </div>
  );
}
