"use client";

import React, { useEffect, useMemo, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { useQueryClient } from "@tanstack/react-query";

import {
  Search,
  ShoppingCart,
  Trash2,
  Plus,
  Minus,
  CreditCard,
  Banknote,
  RefreshCw,
  CheckCircle,
  User,
  Building2,
  AlertCircle,
  Loader2,
  Clock,
  ExternalLink,
  XCircle,
} from "lucide-react";

import PageHeader from "@/components/ui/PageHeader";
import Button from "@/components/ui/Button";
import Input from "@/components/ui/Input";
import Modal from "@/components/ui/Modal";
import Badge from "@/components/ui/Badge";

import { formatCurrency } from "@/lib/utils";

import { useProducts } from "@/hooks/useProducts";
import { useAuth } from "@/lib/auth/AuthProvider";

import apiClient, { BRANCH_CHANGED_EVENT } from "@/lib/api/apiClient";
import { salesApi, type PosContext } from "@/lib/api/salesApi";
import { paymentsApi } from "@/lib/api/paymentsApi";
import { useChapaEnabled } from "@/hooks/useChapa";
import { isSafeChapaCheckoutUrl } from "@/lib/payments/chapaCheckoutUrl";

import { productsApi, type Product } from "@/lib/api/productsApi";
import { customersApi, type Customer } from "@/lib/api/customersApi";

import { useToast } from "@/components/ui/ToastProvider";
import { useLocale } from "@/i18n";

interface CartItem {
  product: Product;
  quantity: number;
}

interface ReceiptItem {
  id: number;
  name: string;
  sku?: string;
  quantity: number;
  unitPrice: number;
  discount: number;
  total: number;
}

interface ReceiptOrder {
  id?: string | number;
  reference: string;
  organizationName?: string;
  branchName?: string;
  warehouseName?: string;
  cashierName?: string;
  customerName: string;
  date: string;
  items: ReceiptItem[];
  subtotal: number;
  discountAmount: number;
  taxAmount: number;
  total: number;
  paymentMethod: "cash" | "bank" | "chapa";
  paymentStatus?: string;
  tendered: number;
  change: number;
}

interface PendingChapaCheckout {
  saleOrderId: string | number;
  orderNumber?: string;
  txRef?: string;
  checkoutUrl?: string;
  amount: number;
  currency: string;
  status: string;
  reservationExpiresAt?: string | null;
  idempotencyKey?: string;
  message?: string;
}

const POS_PENDING_CHAPA_KEY = "stockflow_pos_pending_chapa";

function readPendingChapa(): PendingChapaCheckout | null {
  try {
    if (typeof window === "undefined" || !window.sessionStorage) return null;
    const raw = window.sessionStorage.getItem(POS_PENDING_CHAPA_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as PendingChapaCheckout;
    return parsed && parsed.saleOrderId ? parsed : null;
  } catch {
    return null;
  }
}

function savePendingChapa(value: PendingChapaCheckout | null) {
  try {
    if (typeof window === "undefined" || !window.sessionStorage) return;
    if (!value) {
      window.sessionStorage.removeItem(POS_PENDING_CHAPA_KEY);
    } else {
      window.sessionStorage.setItem(POS_PENDING_CHAPA_KEY, JSON.stringify(value));
    }
  } catch {
    // ignore storage errors
  }
}

type PaymentMethod = "cash" | "bank" | "chapa";

function chapaPhoneIsValid(value: string): boolean {
  let digits = value.trim().replace(/[\s()-]/g, "");
  if (digits.startsWith("+251")) digits = `0${digits.slice(4)}`;
  else if (digits.startsWith("251")) digits = `0${digits.slice(3)}`;
  return /^0[79]\d{8}$/.test(digits);
}

function chapaPhoneForApi(value: string): string {
  let digits = value.trim().replace(/[\s()-]/g, "");
  if (digits.startsWith("+251")) digits = `0${digits.slice(4)}`;
  else if (digits.startsWith("251")) digits = `0${digits.slice(3)}`;
  return digits;
}

function nameParts(value: string): { firstName?: string; lastName?: string } {
  const parts = value.trim().split(/\s+/).filter(Boolean);
  return { firstName: parts[0], lastName: parts.length > 1 ? parts.slice(1).join(" ") : undefined };
}

function newPaymentAttemptKey(): string {
  return typeof crypto !== "undefined" && "randomUUID" in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

const PAYMENT_METHOD_API: Record<PaymentMethod, string> = {
  cash: "CASH",
  bank: "BANK",
  chapa: "CHAPA",
};

interface PosProductCardProps {
  product: Product;
  cartQuantity?: number;
  priceLabel: string;
  onSelect: (product: Product) => void;
}

const PosProductCard = React.memo(function PosProductCard({
  product,
  cartQuantity,
  priceLabel,
  onSelect,
}: PosProductCardProps) {
  const hasValidPrice = product.sellingPrice != null && Number(product.sellingPrice) > 0;
  const isOutOfStock = product.quantity <= 0;
  const isDisabled = isOutOfStock || !hasValidPrice;

  return (
    <div
      onClick={() => !isDisabled && onSelect(product)}
      role="button"
      tabIndex={isDisabled ? -1 : 0}
      aria-disabled={isDisabled}
      aria-label={`${product.name}${isOutOfStock ? " — out of stock" : !hasValidPrice ? " — price unavailable" : ""}`}
      onKeyDown={(event) => {
        if (isDisabled) return;
        if (event.key === "Enter" || event.key === " ") {
          event.preventDefault();
          onSelect(product);
        }
      }}
      className={`relative flex cursor-pointer flex-col justify-between rounded-xl border bg-white p-3.5 transition-all dark:bg-gray-800 ${
        isDisabled
          ? "cursor-not-allowed border-gray-200 opacity-50 dark:border-gray-700"
          : "border-gray-200 hover:border-blue-500 hover:shadow-md dark:border-gray-700"
      }`}
    >
      <div>
        <div className="mb-1 flex items-start justify-between gap-1">
          <span className="font-mono text-[10px] uppercase tracking-wider text-gray-500">
            {product.sku}
          </span>
          <Badge
            variant={
              isOutOfStock
                ? "danger"
                : product.quantity <= (product.reorderLevel ?? 0)
                  ? "warning"
                  : "success"
            }
          >
            {product.quantity} {product.unit}
          </Badge>
        </div>
        <div>
          <h2 className="line-clamp-2 text-sm font-semibold leading-tight text-gray-900 dark:text-gray-100">
            {product.name}
          </h2>
          <p className="mt-0.5 text-xs text-gray-500">
            {product.categoryName || "Uncategorized"}
            {(product.reservedQuantity ?? 0) > 0
              ? ` · ${product.reservedQuantity} reserved`
              : ""}
          </p>
        </div>
      </div>
      <div className="mt-3 flex items-center justify-between border-t border-gray-100 pt-2 dark:border-gray-700/50">
        <span className="text-sm font-bold text-blue-600 dark:text-blue-400">
          {priceLabel}
        </span>
        {cartQuantity != null && cartQuantity > 0 && (
          <span className="flex h-6 w-6 items-center justify-center rounded-full bg-blue-600 text-xs font-bold text-white">
            {cartQuantity}
          </span>
        )}
      </div>
    </div>
  );
});

export default function POSPage() {
  const router = useRouter();
  const { t, locale } = useLocale();
  const { toast } = useToast();
  const { user, hasPermission } = useAuth();
  const canCreateSale = hasPermission("SALE_CREATE");
  const canCreatePayment = hasPermission("PAYMENT_CREATE");
  const canOverrideDiscount = hasPermission("PRICE_CHANGE_APPROVE");
  const canManageSettings = hasPermission("SYSTEM_SETTINGS_MANAGE");
  const canReadCustomers = hasPermission("CUSTOMER_READ");
  const { data: chapaEnabled = false } = useChapaEnabled();
  const queryClient = useQueryClient();

  // Backend-owned context. The browser renders these values; it never
  // chooses an organization, branch, warehouse or cashier for a sale.
  const [context, setContext] = useState<PosContext | null>(null);
  const [contextLoading, setContextLoading] = useState(true);
  const [contextError, setContextError] = useState<string | null>(null);
  const [contextErrorCode, setContextErrorCode] = useState<string | null>(null);
  const [superAdminBranches, setSuperAdminBranches] = useState<
    Array<{ id: string; code: string; name: string; active: boolean; sellingEnabled?: boolean }>
  >([]);

  const resolvedWarehouseId = context?.warehouse?.id ? Number(context.warehouse.id) : undefined;
  const productsEnabled =
    !contextLoading &&
    !contextError &&
    resolvedWarehouseId !== undefined &&
    Number.isFinite(resolvedWarehouseId);
  const {
    data: products = [],
    isLoading: loadingProducts,
    isError: productsFailed,
    error: productsError,
    isFetching: fetchingProducts,
    refetch: refetchProducts,
  } = useProducts(resolvedWarehouseId, productsEnabled);

  const previousWarehouseIdRef = useRef<number | undefined>(undefined);

  const [search, setSearch] = useState("");
  const [selectedCategory, setSelectedCategory] = useState<string>("All");
  const [cart, setCart] = useState<CartItem[]>([]);
  const [customerOptions, setCustomerOptions] = useState<Customer[]>([]);
  const [selectedCustomerId, setSelectedCustomerId] = useState("");
  const [customerName, setCustomerName] = useState("");
  const [chapaEmail, setChapaEmail] = useState("");
  const [chapaPhone, setChapaPhone] = useState("");
  const [discountPercent, setDiscountPercent] = useState<number>(0);
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>("cash");
  const [tenderedAmount, setTenderedAmount] = useState<string>("");
  const [receiptOrder, setReceiptOrder] = useState<ReceiptOrder | null>(null);
  const [pendingChapa, setPendingChapa] = useState<PendingChapaCheckout | null>(null);
  const [chapaActionLoading, setChapaActionLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const chapaInFlight = useRef(false);
  const pendingChapaRestored = useRef(false);

  const idempotencyKey = useRef<string>(
    typeof crypto !== "undefined" && "randomUUID" in crypto
      ? crypto.randomUUID()
      : `sale-${Date.now()}-${Math.random().toString(36).slice(2)}`,
  );

  const loadContext = React.useCallback(async (invalidateProducts = false) => {
    setContextLoading(true);
    try {
      const posContext = await salesApi.posContext();
      setContext(posContext);
      setContextError(null);
      setContextErrorCode(null);
      if (invalidateProducts) {
        await queryClient.invalidateQueries({ queryKey: ["products"] });
      }
    } catch (error: unknown) {
      const e = error as {
        response?: { data?: { message?: string; code?: string } };
        message?: string;
      };
      const message =
        e.response?.data?.message ??
        e.message ??
        "Your POS context could not be resolved. Contact an administrator.";
      const code = e.response?.data?.code ?? null;
      setContext(null);
      setContextError(String(message));
      setContextErrorCode(code);
      if (
        user?.role === "SUPER_ADMIN" &&
        (code === "NO_ASSIGNED_BRANCH" || code === "BRANCH_DISABLED")
      ) {
        try {
          const { data } = await apiClient.get<
            Array<{ id: string; code: string; name: string; active: boolean; sellingEnabled?: boolean }>
          >("/organizations/branches");
          if (Array.isArray(data)) {
            setSuperAdminBranches(
              data.filter((b) => b.active && b.sellingEnabled !== false),
            );
          }
        } catch {
          setSuperAdminBranches([]);
        }
      }
    } finally {
      setContextLoading(false);
    }
  }, [queryClient, user?.role]);

  useEffect(() => {
    void loadContext();
  }, [loadContext]);

  useEffect(() => {
    if (!canReadCustomers) return;
    let active = true;
    void customersApi.list(0, 100).then((customers) => {
      if (active) setCustomerOptions(customers);
    }).catch(() => {
      if (active) setCustomerOptions([]);
    });
    return () => { active = false; };
  }, [canReadCustomers, user?.id]);

  useEffect(() => {
    // Restore a pending checkout once per mount. readPendingChapa() returns a
    // fresh object each call, so an unguarded setPendingChapa here re-renders
    // on every run; with an unstable dependency that becomes an infinite loop.
    if (pendingChapaRestored.current) return;
    pendingChapaRestored.current = true;
    const stored = readPendingChapa();
    if (!stored) return;
    setPendingChapa(stored);
    if (stored.txRef && typeof paymentsApi.chapaTransaction === "function") {
      void paymentsApi
        .chapaTransaction(stored.txRef)
        .then((tx) => {
          if (!tx) return;
          if (tx.status === "COMPLETED") {
            savePendingChapa(null);
            setPendingChapa(null);
            toast("success", "Chapa payment verified", `Transaction ${tx.txRef} is completed.`);
            void Promise.all([
              queryClient.invalidateQueries({ queryKey: ["sales"] }),
              queryClient.invalidateQueries({ queryKey: ["products"] }),
              queryClient.invalidateQueries({ queryKey: ["inventory"] }),
            ]);
          } else {
            const updated: PendingChapaCheckout = {
              ...stored,
              status: tx.status,
              reservationExpiresAt: tx.reservationExpiresAt ?? stored.reservationExpiresAt,
            };
            savePendingChapa(updated);
            setPendingChapa(updated);
          }
        })
        .catch(() => {
          // keep local pending view for manual refresh/retry
        });
    }
  }, [queryClient, toast]);

  useEffect(() => {
    const handleBranchChange = () => {
      void loadContext(true);
    };
    window.addEventListener(BRANCH_CHANGED_EVENT, handleBranchChange);
    return () => window.removeEventListener(BRANCH_CHANGED_EVENT, handleBranchChange);
  }, [loadContext]);

  useEffect(() => {
    if (
      previousWarehouseIdRef.current !== undefined &&
      resolvedWarehouseId !== undefined &&
      previousWarehouseIdRef.current !== resolvedWarehouseId
    ) {
      setCart([]);
      setDiscountPercent(0);
      setTenderedAmount("");
      void queryClient.invalidateQueries({ queryKey: ["products"] });
    }
    previousWarehouseIdRef.current = resolvedWarehouseId;
  }, [resolvedWarehouseId, queryClient]);

  const categories = useMemo(() => {
    const names = products
      .map((p) => p.categoryName)
      .filter((c): c is string => Boolean(c));
    return ["All", ...Array.from(new Set(names))];
  }, [products]);

  const filteredProducts = useMemo(() => {
    const q = search.trim().toLowerCase();
    return products.filter((product) => {
      const name = product.name?.toLowerCase() ?? "";
      const sku = product.sku?.toLowerCase() ?? "";
      const barcode = product.barcode?.toLowerCase() ?? "";
      const matchesSearch = !q || name.includes(q) || sku.includes(q) || barcode.includes(q);
      const matchesCategory =
        selectedCategory === "All" || product.categoryName === selectedCategory;
      return matchesSearch && matchesCategory && product.active === true;
    });
  }, [products, search, selectedCategory]);

  const addToCart = React.useCallback((product: Product) => {
    if (product.sellingPrice == null || Number(product.sellingPrice) <= 0) {
      toast("error", "Price unavailable", `${product.name} does not have a valid selling price.`);
      return;
    }
    if (product.quantity <= 0) {
      toast("error", "Out of stock", `${product.name} has 0 units available.`);
      return;
    }
    setCart((prev) => {
      const existing = prev.find((i) => i.product.id === product.id);
      if (existing) {
        if (existing.quantity >= product.quantity) {
          toast(
            "warning",
            "Stock limit reached",
            `Only ${product.quantity} units available in stock.`,
          );
          return prev;
        }
        return prev.map((i) =>
          i.product.id === product.id ? { ...i, quantity: i.quantity + 1 } : i,
        );
      }
      return [...prev, { product, quantity: 1 }];
    });
  }, [toast]);

  const updateQuantity = (productId: number, delta: number) => {
    setCart((prev) =>
      prev
        .map((item) => {
          if (item.product.id !== productId) return item;
          const next = item.quantity + delta;
          if (next <= 0) return null;
          if (next > item.product.quantity) {
            toast(
              "warning",
              "Stock limit",
              `Only ${item.product.quantity} available.`,
            );
            return item;
          }
          return { ...item, quantity: next };
        })
        .filter((item): item is CartItem => item !== null),
    );
  };

  const removeFromCart = (productId: number) =>
    setCart((prev) => prev.filter((i) => i.product.id !== productId));

  const clearCart = () => {
    setCart([]);
    setDiscountPercent(0);
    setTenderedAmount("");
    idempotencyKey.current =
      typeof crypto !== "undefined" && "randomUUID" in crypto
        ? crypto.randomUUID()
        : `sale-${Date.now()}-${Math.random().toString(36).slice(2)}`;
  };

  // Tax rate is supplied by the backend POS context, never guessed here.
  const taxRate = Number(context?.taxRate ?? 0);
  const maxDiscountPercent = canOverrideDiscount
    ? 100
    : Number(context?.config?.maxDiscountPercent ?? 15);
  const subtotal = useMemo(
    () =>
      cart.reduce(
        (sum, item) =>
          sum + Number(item.product.sellingPrice || 0) * item.quantity,
        0,
      ),
    [cart],
  );
  const discountAmount = Math.round(((subtotal * discountPercent) / 100 + Number.EPSILON) * 100) / 100;
  const taxableAmount = Math.max(0, subtotal - discountAmount);
  const taxAmount = context?.taxEnabled
    ? Math.round((taxableAmount * taxRate + Number.EPSILON) * 100) / 100
    : 0;
  const total = taxableAmount + taxAmount;
  const tendered = Number.parseFloat(tenderedAmount) || 0;
  const change = tendered > total ? tendered - total : 0;

  const buildSaleItems = () =>
    cart.map((item) => ({
      productId: item.product.id,
      quantity: item.quantity,
      unitPrice: Number(item.product.sellingPrice || 0),
      discount: 0,
    }));

  const handleCheckout = async () => {
    if (!canCreateSale || !context || contextError) {
      toast(
        "error",
        "POS unavailable",
        contextError ??
          "Your selling branch and warehouse must be resolved before you can sell.",
      );
      return;
    }
    if (cart.length === 0) {
      toast("error", "Cart is empty", "Add products to cart before checkout.");
      return;
    }
    if (submitting) return;
    if (paymentMethod === "cash" && tendered < total) {
      toast("warning", "Insufficient payment", "Tendered amount is less than the total.");
      return;
    }

    const saleItems = buildSaleItems();

    // Chapa: the sale is created UNPAID with temporary stock reservation.
    // Only server-side Chapa verification can settle it and deduct physical stock.
    if (paymentMethod === "chapa") {
      if (!canCreatePayment) {
        toast(
          "error",
          "Permission Denied",
          "You need PAYMENT_CREATE to start a Chapa checkout.",
        );
        return;
      }
      let resolvedPhone = chapaPhone.trim();
      let resolvedEmail = chapaEmail.trim();
      if (!resolvedPhone && resolvedEmail && chapaPhoneIsValid(resolvedEmail)) {
        resolvedPhone = resolvedEmail;
        resolvedEmail = "";
      }
      if (resolvedPhone && !chapaPhoneIsValid(resolvedPhone)) {
        toast("warning", "Invalid phone number", "Enter a valid Ethiopian mobile number (09XXXXXXXX or 07XXXXXXXX).");
        return;
      }
      if (resolvedEmail && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(resolvedEmail)) {
        toast("warning", "Invalid email", "Enter a valid customer email address or leave it blank.");
        return;
      }
      if (!resolvedPhone && !resolvedEmail) {
        toast("warning", "Customer contact required", "Enter the customer phone number (09XXXXXXXX or 07XXXXXXXX) or email address.");
        return;
      }
      const customerEmail = resolvedEmail || undefined;
      const customerPhone = resolvedPhone ? chapaPhoneForApi(resolvedPhone) : undefined;
      if (total <= 0 || !Number.isFinite(total)) {
        toast("error", "Invalid amount", "Amount must be a positive number.");
        return;
      }
      if (chapaInFlight.current || submitting) return;
      if (pendingChapa && pendingChapa.status === "PENDING") {
        if (pendingChapa.checkoutUrl || pendingChapa.txRef) {
          toast("info", "Pending Chapa checkout", pendingChapa.checkoutUrl
            ? "Resume or reconcile the active Chapa checkout before starting another payment."
            : "This checkout needs reconciliation. Verify or cancel it below before starting another payment.");
          return;
        }
        // A lost HTTP response can hide the server-generated tx_ref. Replaying
        // the same sale + idempotency key safely returns the existing checkout
        // or its reconciliation reference; it never initializes a second one.
      }
      chapaInFlight.current = true;
      setSubmitting(true);
      let activeSaleOrderId: string | number | undefined = pendingChapa?.saleOrderId;
      let activeOrderNumber = pendingChapa?.orderNumber;
      let activeAmount = pendingChapa?.amount ?? total;
      try {
        let saleOrderId = activeSaleOrderId;
        let orderNumber = activeOrderNumber;
        let amount = activeAmount;

        if (!saleOrderId || pendingChapa?.status === "CANCELLED" || pendingChapa?.status === "EXPIRED") {
          const created = await salesApi.create({
            discount: discountAmount,
            paymentMethod: "CHAPA",
            paymentStatus: "UNPAID",
            customerId: selectedCustomerId ? Number(selectedCustomerId) : undefined,
            customerName: customerName.trim() || undefined,
            idempotencyKey: idempotencyKey.current,
            items: saleItems,
          });
          saleOrderId = created?.id;
          orderNumber = created?.orderNumber ?? created?.reference ?? undefined;
          if (!saleOrderId) throw new Error("Sale could not be created");
          amount = Number(created?.finalAmount ?? created?.total ?? total);
          activeSaleOrderId = saleOrderId;
          activeOrderNumber = orderNumber;
          activeAmount = amount;
          const checkoutIdempotencyKey = `pos-${idempotencyKey.current}-${saleOrderId}`;
          const pendingRecord: PendingChapaCheckout = {
            saleOrderId,
            orderNumber,
            amount,
            currency: context?.currency ?? "ETB",
            status: "PENDING",
            idempotencyKey: checkoutIdempotencyKey,
          };
          savePendingChapa(pendingRecord);
          setPendingChapa(pendingRecord);
        }

        const initAttemptKey = pendingChapa?.status === "FAILED"
          ? `pos-${idempotencyKey.current}-${saleOrderId}-${newPaymentAttemptKey()}`
          : pendingChapa?.idempotencyKey ?? `pos-${idempotencyKey.current}-${saleOrderId}`;
        const init = await paymentsApi.chapaInitialize({
          saleOrderId,
          amount,
          currency: context?.currency ?? "ETB",
          customerEmail,
          firstName: nameParts(customerName).firstName,
          lastName: nameParts(customerName).lastName,
          phoneNumber: customerPhone,
          idempotencyKey: initAttemptKey,
        });
        const checkoutUrl = init?.checkoutUrl;
        if (typeof checkoutUrl !== "string" || !isSafeChapaCheckoutUrl(checkoutUrl)) {
          throw new Error("Chapa did not return a valid checkout URL");
        }
        const pendingRecord: PendingChapaCheckout = {
          saleOrderId,
          orderNumber,
          txRef: init.txRef,
          checkoutUrl,
          amount: Number(init.amount ?? amount),
          currency: init.currency ?? context?.currency ?? "ETB",
          status: init.status ?? "PENDING",
          reservationExpiresAt: init.reservationExpiresAt ?? null,
          idempotencyKey: initAttemptKey,
        };
        savePendingChapa(pendingRecord);
        setPendingChapa(pendingRecord);
        toast("success", "Stock reserved — redirecting to Chapa", "Complete payment on Chapa's secure checkout.");
        await Promise.all([
          queryClient.invalidateQueries({ queryKey: ["sales"] }),
          queryClient.invalidateQueries({ queryKey: ["products"] }),
          queryClient.invalidateQueries({ queryKey: ["inventory"] }),
        ]);
        window.location.assign(checkoutUrl);
        return;
      } catch (error: unknown) {
        const e = error as {
          response?: { status?: number; data?: { message?: string; code?: string; requestId?: string; transactionReference?: string }; headers?: Record<string, string> };
          request?: unknown;
          config?: { headers?: Record<string, string> };
          code?: string;
          message?: string;
        };
        const body = e.response?.data;
        const requestId = body?.requestId ?? e.response?.headers?.["x-request-id"]
          ?? e.config?.headers?.["X-Request-ID"] ?? e.config?.headers?.["x-request-id"];
        const transactionReference = body?.transactionReference;
        if (transactionReference && activeSaleOrderId) {
          const unresolved: PendingChapaCheckout = {
            saleOrderId: activeSaleOrderId,
            orderNumber: activeOrderNumber,
            txRef: transactionReference,
            amount: activeAmount,
            currency: context?.currency ?? "ETB",
            status: "PENDING",
            message: body?.message,
            idempotencyKey: pendingChapa?.idempotencyKey ?? `pos-${idempotencyKey.current}-${activeSaleOrderId}`,
          };
          savePendingChapa(unresolved);
          setPendingChapa(unresolved);
        }
        const safeProviderRejection = body?.code === "CHAPA_INITIALIZATION_REJECTED"
          || body?.code === "CHAPA_PROVIDER_CONFIGURATION"
          || body?.code === "CHAPA_NOT_CONFIGURED"
          || body?.code === "CHAPA_PAYMENT_ERROR";
        const ambiguous = body?.code === "CHAPA_RECONCILIATION_REQUIRED"
          || (!e.response && Boolean(e.request))
          || (Boolean(e.response && e.response.status && e.response.status >= 500) && !safeProviderRejection);
        if (ambiguous) {
          if (!transactionReference && activeSaleOrderId) {
            const unresolved: PendingChapaCheckout = {
              saleOrderId: activeSaleOrderId,
              orderNumber: activeOrderNumber,
              amount: activeAmount,
              currency: context?.currency ?? "ETB",
              status: "PENDING",
              message: body?.message,
              idempotencyKey: pendingChapa?.idempotencyKey ?? `pos-${idempotencyKey.current}-${activeSaleOrderId}`,
            };
            savePendingChapa(unresolved);
            setPendingChapa(unresolved);
          }
          toast("warning", "Checkout needs reconciliation", `We could not confirm whether Chapa created checkout. Do not start another payment yet.${transactionReference ? ` Transaction ${transactionReference}.` : ""}${requestId ? ` Request ID ${requestId}.` : ""}`);
        } else {
          if (activeSaleOrderId) {
            const rejected: PendingChapaCheckout = {
              saleOrderId: activeSaleOrderId,
              orderNumber: activeOrderNumber,
              amount: activeAmount,
              currency: context?.currency ?? "ETB",
              status: "FAILED",
              message: body?.message,
            };
            savePendingChapa(rejected);
            setPendingChapa(rejected);
          }
          const msg = String(body?.message ?? e.message ?? "Unable to start checkout.");
          toast("error", "Chapa checkout unavailable", `${msg}${requestId && !body?.message?.includes(requestId) ? ` (Request ID: ${requestId})` : ""}`);
        }
      } finally {
        chapaInFlight.current = false;
        setSubmitting(false);
      }
      return;
    }

    // Cash and bank: the sale is paid at the till.
    try {
      setSubmitting(true);
      const created = await salesApi.create({
        discount: discountAmount,
        paymentMethod: PAYMENT_METHOD_API[paymentMethod],
        paymentStatus: "PAID",
        amountReceived: paymentMethod === "cash" ? tendered : total,
        customerId: selectedCustomerId ? Number(selectedCustomerId) : undefined,
        customerName: customerName.trim() || undefined,
        idempotencyKey: idempotencyKey.current,
        items: saleItems,
      });

      const reference = created?.orderNumber ?? created?.reference ?? "Sale recorded";
      const receiptItems: ReceiptItem[] = (created?.items ?? []).map((item, idx) => ({
        id: item.productId ?? item.id ?? idx,
        name: item.productName ?? "Product",
        sku: item.productSku ?? undefined,
        quantity: item.quantity ?? 1,
        unitPrice: Number(item.unitPrice ?? 0),
        discount: Number(item.discount ?? 0),
        total: Number(item.total ?? Number(item.unitPrice ?? 0) * (item.quantity ?? 1)),
      }));

      // Everything on this receipt comes from the persisted server response,
      // including the branch and warehouse the backend resolved at creation.
      setReceiptOrder({
        id: created?.id,
        reference,
        organizationName: created?.organizationName ?? undefined,
        branchName: created?.branchName ?? created?.branch?.name ?? undefined,
        warehouseName: created?.warehouseName ?? undefined,
        cashierName: created?.cashier?.name ?? (user ? user.fullName || user.username : undefined),
        customerName: created?.customerName ?? context?.walkInCustomerName ?? "Walk-in Customer",
        date: created?.createdAt
          ? new Date(created.createdAt).toISOString()
          : new Date().toISOString(),
        items: receiptItems,
        subtotal: Number(created?.totalAmount ?? subtotal),
        discountAmount: Number(created?.discount ?? discountAmount),
        taxAmount: Number(created?.tax ?? taxAmount),
        total: Number(created?.finalAmount ?? created?.total ?? total),
        paymentMethod,
        paymentStatus: created?.paymentStatus ?? "PAID",
        tendered: Number(created?.amountReceived ?? (paymentMethod === "cash" ? tendered : total)),
        change: Number(created?.changeAmount ?? (paymentMethod === "cash" ? change : 0)),
      });

      toast("success", "Sale completed", `Transaction ${reference} saved.`);
      clearCart();
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ["sales"] }),
        queryClient.invalidateQueries({ queryKey: ["products"] }),
        queryClient.invalidateQueries({ queryKey: ["inventory"] }),
        queryClient.invalidateQueries({ queryKey: ["stock-movements"] }),
        queryClient.invalidateQueries({ queryKey: ["payments"] }),
        queryClient.invalidateQueries({ queryKey: ["dashboard"] }),
        queryClient.invalidateQueries({ queryKey: ["reports"] }),
      ]);
    } catch (error: unknown) {
      const e = error as {
        response?: { data?: { message?: string; error?: string; code?: string } };
        message?: string;
      };
      const message =
        e.response?.data?.message ??
        e.response?.data?.error ??
        e.message ??
        "Unable to complete sale. Please try again.";
      toast("error", "Sale failed", String(message));
    } finally {
      setSubmitting(false);
    }
  };

  const resolvePendingChapaCheckout = async () => {
    if (!pendingChapa || pendingChapa.txRef || pendingChapa.checkoutUrl || !pendingChapa.idempotencyKey) return;
    setChapaActionLoading(true);
    try {
      const result = await paymentsApi.chapaInitialize({
        saleOrderId: pendingChapa.saleOrderId,
        amount: pendingChapa.amount,
        currency: pendingChapa.currency,
        idempotencyKey: pendingChapa.idempotencyKey,
      });
      if (!isSafeChapaCheckoutUrl(result?.checkoutUrl)) {
        throw new Error("The existing checkout has not returned a usable URL yet.");
      }
      const resumed: PendingChapaCheckout = {
        ...pendingChapa,
        txRef: result.txRef,
        checkoutUrl: result.checkoutUrl,
        status: result.status ?? "PENDING",
        reservationExpiresAt: result.reservationExpiresAt ?? pendingChapa.reservationExpiresAt,
      };
      savePendingChapa(resumed);
      setPendingChapa(resumed);
      toast("success", "Checkout recovered", "Continuing to the existing Chapa checkout.");
      window.location.assign(result.checkoutUrl);
    } catch (error: unknown) {
      const e = error as {
        response?: { status?: number; data?: { message?: string; code?: string; requestId?: string; transactionReference?: string }; headers?: Record<string, string> };
        config?: { headers?: Record<string, string> };
        request?: unknown;
        message?: string;
      };
      const body = e.response?.data;
      const transactionReference = body?.transactionReference;
      const requestId = body?.requestId ?? e.response?.headers?.["x-request-id"]
        ?? e.config?.headers?.["X-Request-ID"] ?? e.config?.headers?.["x-request-id"];
      if (transactionReference) {
        const unresolved = { ...pendingChapa, txRef: transactionReference, message: body?.message };
        savePendingChapa(unresolved);
        setPendingChapa(unresolved);
      }
      const safeProviderRejection = body?.code === "CHAPA_INITIALIZATION_REJECTED"
        || body?.code === "CHAPA_PROVIDER_CONFIGURATION"
        || body?.code === "CHAPA_NOT_CONFIGURED"
        || body?.code === "CHAPA_PAYMENT_ERROR";
      const ambiguous = body?.code === "CHAPA_RECONCILIATION_REQUIRED"
        || (!e.response && Boolean(e.request))
        || (Boolean(e.response?.status && e.response.status >= 500) && !safeProviderRejection);
      if (ambiguous) {
        toast("warning", "Checkout needs reconciliation", `Do not start another payment.${transactionReference ? ` Transaction ${transactionReference}.` : ""}${requestId ? ` Request ID ${requestId}.` : ""}`);
      } else {
        toast("error", "Checkout not ready", `${body?.message ?? e.message ?? "The existing checkout could not be recovered."}${requestId ? ` (Request ID: ${requestId})` : ""}`);
      }
    } finally {
      setChapaActionLoading(false);
    }
  };

  return (
    <div className="space-y-4">
      <PageHeader
        title={t('POS.title')}
        subtitle="Rapid barcode checkout with server-resolved branch and warehouse"
        actions={
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={() => void loadContext(true)}
              disabled={contextLoading}
            >
              <RefreshCw size={14} className={contextLoading ? "animate-spin" : ""} />
              Refresh context
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={clearCart}
              disabled={cart.length === 0}
            >
              Clear Cart
            </Button>
          </div>
        }
      />

      {/* Backend-resolved selling context. No customer or warehouse selector lives here. */}
      <div className="rounded-xl border border-gray-200 bg-white p-4 shadow-sm dark:border-gray-700 dark:bg-gray-800">
        {contextLoading ? (
          <div className="flex items-center gap-2 text-sm text-gray-500">
            <Loader2 size={16} className="animate-spin" />
            Resolving your selling branch and warehouse...
          </div>
        ) : contextError || !context ? (
          <div className="flex items-start gap-2 text-sm text-red-600 dark:text-red-400">
            <AlertCircle size={16} className="mt-0.5 shrink-0" />
            <div>
              <span className="font-semibold">POS context unavailable.</span>{" "}
              {contextError ?? (
                "No selling context was returned. An authorized administrator must assign your branch and configure its default selling warehouse before sales can be recorded."
              )}
              {(contextErrorCode === "NO_DEFAULT_SELLING_WAREHOUSE" ||
                contextErrorCode === "WAREHOUSE_DISABLED" ||
                contextErrorCode === "WAREHOUSE_NOT_SELLING" ||
                contextErrorCode === "WAREHOUSE_BRANCH_MISMATCH") &&
                canManageSettings && (
                <div className="mt-2">
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => router.push("/settings")}
                  >
                    Configure default warehouse
                  </Button>
                </div>
              )}
              {user?.role === "SUPER_ADMIN" &&
                (contextErrorCode === "NO_ASSIGNED_BRANCH" || contextErrorCode === "BRANCH_DISABLED") &&
                superAdminBranches.length > 0 && (
                <div className="mt-2 flex flex-wrap items-center gap-2">
                  <select
                    aria-label="Select selling branch"
                    defaultValue=""
                    onChange={(event) => {
                      const branchId = event.target.value;
                      if (!branchId || !user?.id) return;
                      localStorage.setItem(`stockflow_branch_${user.id}`, branchId);
                      window.dispatchEvent(new CustomEvent(BRANCH_CHANGED_EVENT, { detail: { branchId } }));
                    }}
                    className="rounded-md border border-gray-300 bg-white px-2.5 py-1.5 text-xs text-gray-800 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-100"
                  >
                    <option value="">Select selling branch...</option>
                    {superAdminBranches.map((branch) => (
                      <option key={branch.id} value={branch.id}>
                        {branch.name} ({branch.code})
                      </option>
                    ))}
                  </select>
                </div>
              )}
            </div>
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-3 text-sm sm:grid-cols-3">
            <div className="flex items-center gap-2">
              <Building2 size={16} className="text-blue-500" />
              <span className="text-gray-500">Selling Branch:</span>
              <span className="font-semibold text-gray-900 dark:text-gray-100">
                {context.branch?.name ?? "—"}
              </span>
            </div>
            <div className="flex items-center gap-2">
              <Building2 size={16} className="text-emerald-500" />
              <span className="text-gray-500">Selling Warehouse:</span>
              <span className="font-semibold text-gray-900 dark:text-gray-100">
                {context.warehouse?.name ?? "—"}
              </span>
            </div>
            <div className="flex items-center gap-2">
              <User size={16} className="text-purple-500" />
              <span className="text-gray-500">Cashier:</span>
              <span className="font-semibold text-gray-900 dark:text-gray-100">
                {context.cashier?.name ?? context.cashier?.username ?? "—"}
              </span>
            </div>
            <div className="col-span-full flex items-center gap-2 text-xs text-gray-500">
              Organization: {context.organization?.name ?? "—"} · Currency: {context.currency ?? "ETB"}
              · Customer: {context.walkInCustomerName ?? "Walk-in Customer"} (assigned by server)
            </div>
          </div>
        )}
      </div>

      <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-12">
        {/* Product catalog */}
        <div className="space-y-4 lg:col-span-7 xl:col-span-8">
          <div className="flex flex-col gap-3 rounded-xl border border-gray-200 bg-white p-4 shadow-sm dark:border-gray-700 dark:bg-gray-800 sm:flex-row">
            <div className="relative flex-1">
              <Search
                className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-500"
                size={18}
              />
              <input
                type="text"
                aria-label={t('POS.searchProducts')}
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                onKeyDown={(event) => {
                  if (event.key !== "Enter") return;
                  const rawQuery = search.trim();
                  const query = rawQuery.toLowerCase();
                  if (!query) return;
                  const scannedProduct = products.find((product) => {
                    if (!product.active) return false;
                    return product.barcode?.trim().toLowerCase() === query
                      || product.sku?.trim().toLowerCase() === query;
                  });
                  if (scannedProduct) {
                    event.preventDefault();
                    addToCart(scannedProduct);
                    setSearch("");
                    return;
                  }
                  if (productsEnabled && typeof productsApi.lookupBarcode === "function") {
                    event.preventDefault();
                    void productsApi
                      .lookupBarcode(rawQuery, resolvedWarehouseId)
                      .then((found) => {
                        addToCart(found);
                        setSearch("");
                      })
                      .catch(() => {
                        // Fall back to regular catalog filtering when barcode lookup misses.
                      });
                  }
                }}
                placeholder={t('POS.searchProducts')}
                className="w-full rounded-lg border border-gray-200 bg-gray-50 py-2 pl-10 pr-4 text-sm text-gray-900 focus:outline-none focus:ring-2 focus:ring-blue-500 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-100"
              />
            </div>
            <div className="flex items-center gap-2 overflow-x-auto pb-1 sm:pb-0">
              {categories.map((category) => (
                <button
                  key={category}
                  type="button"
                  onClick={() => setSelectedCategory(category)}
                  className={`whitespace-nowrap rounded-lg px-3 py-1.5 text-xs font-medium transition-colors ${
                    selectedCategory === category
                      ? "bg-blue-600 text-white shadow-sm"
                      : "bg-gray-100 text-gray-600 hover:bg-gray-200 dark:bg-gray-700 dark:text-gray-300"
                  }`}
                >
                  {category}
                </button>
              ))}
            </div>
          </div>

          {productsEnabled &&
            !loadingProducts &&
            products.length > 0 &&
            products.every((p) => !p.active || p.quantity <= 0) && (
              <div className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800 dark:border-amber-800/50 dark:bg-amber-950/30 dark:text-amber-300">
                All active products currently have 0 stock in {context?.warehouse?.name ?? "this warehouse"}.
              </div>
            )}

          <div className="grid max-h-[620px] grid-cols-2 gap-3 overflow-y-auto pr-1 sm:grid-cols-3 xl:grid-cols-4">
            {contextLoading ? (
              Array.from({ length: 8 }).map((_, index) => (
                <div key={index} className="h-36 animate-pulse rounded-xl bg-gray-100 dark:bg-gray-800" />
              ))
            ) : contextError || !context || !productsEnabled ? (
              <div className="col-span-full py-16 text-center text-sm text-gray-500 dark:text-gray-500">
                Product catalog is paused until a valid selling branch and warehouse context is available.
              </div>
            ) : loadingProducts || (fetchingProducts && products.length === 0) ? (
              Array.from({ length: 8 }).map((_, index) => (
                <div key={index} className="h-36 animate-pulse rounded-xl bg-gray-100 dark:bg-gray-800" />
              ))
            ) : productsFailed && products.length === 0 ? (
              <div className="col-span-full flex flex-col items-center gap-3 py-16 text-center">
                <p className="text-sm text-red-600 dark:text-red-400">
                  {productsError instanceof Error ? productsError.message : "Products could not be loaded."}
                </p>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => void refetchProducts()}
                  disabled={fetchingProducts}
                >
                  {fetchingProducts ? "Retrying..." : "Retry loading products"}
                </Button>
              </div>
            ) : products.length === 0 ? (
              <div className="col-span-full py-16 text-center text-sm text-gray-500 dark:text-gray-500">
                No active products are available in {context.warehouse?.name ?? "this warehouse"}.
              </div>
            ) : filteredProducts.length === 0 ? (
              <div className="col-span-full flex flex-col items-center gap-2 py-16 text-center text-gray-500">
                <span>No products match your search or filter.</span>
                {(search.trim() !== "" || selectedCategory !== "All") && (
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => {
                      setSearch("");
                      setSelectedCategory("All");
                    }}
                  >
                    Clear search &amp; filters
                  </Button>
                )}
              </div>
            ) : (
              filteredProducts.map((product) => {
                const inCart = cart.find((i) => i.product.id === product.id);
                const hasValidPrice = product.sellingPrice != null && Number(product.sellingPrice) > 0;
                return (
                  <PosProductCard
                    key={product.id}
                    product={product}
                    cartQuantity={inCart?.quantity}
                    priceLabel={hasValidPrice ? formatCurrency(product.sellingPrice) : "Price N/A"}
                    onSelect={addToCart}
                  />
                );
              })
            )}
          </div>
        </div>

        {/* Cart */}
        <div className="flex h-[700px] flex-col rounded-xl border border-gray-200 bg-white shadow-sm dark:border-gray-700 dark:bg-gray-800 lg:col-span-5 xl:col-span-4">
          <div className="flex items-center justify-between border-b border-gray-200 p-4 dark:border-gray-700">
            <div className="flex items-center gap-1.5">
              <User size={14} className="text-gray-500" />
              {canReadCustomers ? (
                <select
                  aria-label="Sale customer"
                  className="max-w-52 rounded-md border border-gray-200 bg-white px-2 py-1 text-xs text-gray-700 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-200"
                  value={selectedCustomerId}
                  onChange={(event) => {
                    const id = event.target.value;
                    const customer = customerOptions.find((option) => String(option.id) === id);
                    setSelectedCustomerId(id);
                    setCustomerName(customer?.name ?? "");
                    setChapaPhone(customer?.phone ?? "");
                    setChapaEmail(customer?.email ?? "");
                  }}
                >
                  <option value="">Walk-in customer</option>
                  {customerOptions.map((customer) => (
                    <option key={customer.id} value={customer.id}>{customer.name}</option>
                  ))}
                </select>
              ) : (
                <span className="text-xs text-gray-500">Walk-in customer</span>
              )}
            </div>
          </div>

          {pendingChapa && (
            <div
              data-testid="pending-chapa-banner"
              className="mx-4 mt-3 rounded-lg border border-amber-200 bg-amber-50 p-3 text-xs dark:border-amber-800/60 dark:bg-amber-950/30"
            >
              <div className="flex items-center justify-between gap-2">
                <span className="flex items-center gap-1.5 font-semibold text-amber-900 dark:text-amber-200">
                  <Clock size={14} />
                  Chapa Checkout {pendingChapa.status}
                </span>
                <Badge variant={pendingChapa.status === "PENDING" ? "warning" : "danger"}>
                  {pendingChapa.status}
                </Badge>
              </div>
              <p className="mt-1 text-amber-800 dark:text-amber-300">
                Order {pendingChapa.orderNumber ?? `#${pendingChapa.saleOrderId}`} · {formatCurrency(pendingChapa.amount)}
                {pendingChapa.status === "PENDING"
                  ? " — Stock is temporarily reserved (not yet deducted)."
                  : " — Reserved stock released."}
              </p>
              {pendingChapa.txRef && (
                <p className="mt-1 text-[11px] text-amber-700 dark:text-amber-300">
                  Transaction reference: <span className="font-mono">{pendingChapa.txRef}</span>
                </p>
              )}
              {pendingChapa.reservationExpiresAt && pendingChapa.status === "PENDING" && (
                <p className="mt-0.5 text-[11px] text-amber-700 dark:text-amber-400">
                  Expires at: {new Date(pendingChapa.reservationExpiresAt).toLocaleTimeString()}
                </p>
              )}
              <div className="mt-2 flex flex-wrap gap-1.5">
                {pendingChapa.status === "PENDING" && !pendingChapa.txRef && !pendingChapa.checkoutUrl && (
                  <Button
                    type="button"
                    size="sm"
                    variant="primary"
                    loading={chapaActionLoading}
                    disabled={chapaActionLoading}
                    onClick={() => void resolvePendingChapaCheckout()}
                  >
                    Resolve checkout safely
                  </Button>
                )}
                {pendingChapa.status === "PENDING" && pendingChapa.checkoutUrl && (
                  <Button
                    type="button"
                    size="sm"
                    variant="primary"
                    onClick={() => {
                      if (pendingChapa.checkoutUrl && isSafeChapaCheckoutUrl(pendingChapa.checkoutUrl)) {
                        window.location.assign(pendingChapa.checkoutUrl);
                      }
                    }}
                  >
                    <ExternalLink size={12} /> Resume Checkout
                  </Button>
                )}
                {pendingChapa.txRef && pendingChapa.status === "PENDING" && (
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    disabled={chapaActionLoading}
                    onClick={async () => {
                      if (!pendingChapa.txRef) return;
                      setChapaActionLoading(true);
                      try {
                        const res = await paymentsApi.chapaVerify(pendingChapa.txRef);
                        if (res.verified && res.status === "COMPLETED") {
                          savePendingChapa(null);
                          setPendingChapa(null);
                          clearCart();
                          toast("success", "Payment verified", res.message ?? "Sale completed.");
                          await Promise.all([
                            queryClient.invalidateQueries({ queryKey: ["sales"] }),
                            queryClient.invalidateQueries({ queryKey: ["products"] }),
                            queryClient.invalidateQueries({ queryKey: ["inventory"] }),
                          ]);
                        } else {
                          const nextStatus = res.status;
                          if (nextStatus === "FAILED" || nextStatus === "CANCELLED" || nextStatus === "EXPIRED") {
                            savePendingChapa(null);
                            setPendingChapa(null);
                            await queryClient.invalidateQueries({ queryKey: ["products"] });
                          }
                          toast("info", `Status: ${res.status}`, res.message ?? "Still awaiting payment.");
                        }
                      } catch (err: unknown) {
                        const msg = (err as { message?: string })?.message ?? "Verification failed.";
                        toast("error", "Verification failed", msg);
                      } finally {
                        setChapaActionLoading(false);
                      }
                    }}
                  >
                    Verify Status
                  </Button>
                )}
                {pendingChapa.txRef && pendingChapa.status === "PENDING" && (
                  <Button
                    type="button"
                    size="sm"
                    variant="ghost"
                    disabled={chapaActionLoading}
                    onClick={async () => {
                      if (!pendingChapa.txRef) return;
                      setChapaActionLoading(true);
                      try {
                        const res = await paymentsApi.chapaCancel(pendingChapa.txRef);
                        if (res.status === "COMPLETED" && res.verified) {
                          savePendingChapa(null);
                          setPendingChapa(null);
                          clearCart();
                          toast("success", "Payment already completed", res.message ?? "Sale completed.");
                        } else if (res.status === "CANCELLED" || res.status === "FAILED" || res.status === "EXPIRED") {
                          savePendingChapa(null);
                          setPendingChapa(null);
                          toast("info", "Checkout cancelled", res.message ?? "Stock reservation released.");
                        } else {
                          toast("warning", "Still pending at Chapa", res.message ?? "Reservation held until provider confirms or expires.");
                        }
                        await Promise.all([
                          queryClient.invalidateQueries({ queryKey: ["sales"] }),
                          queryClient.invalidateQueries({ queryKey: ["products"] }),
                          queryClient.invalidateQueries({ queryKey: ["inventory"] }),
                        ]);
                      } catch (err: unknown) {
                        const msg = (err as { message?: string })?.message ?? "Unable to cancel.";
                        toast("error", "Cancel failed", msg);
                      } finally {
                        setChapaActionLoading(false);
                      }
                    }}
                  >
                    <XCircle size={12} /> Cancel
                  </Button>
                )}
                {pendingChapa.status !== "PENDING" && (
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => {
                      savePendingChapa(null);
                      setPendingChapa(null);
                    }}
                  >
                    Dismiss
                  </Button>
                )}
              </div>
            </div>
          )}

          <div className="flex-1 space-y-2.5 divide-y divide-gray-100 overflow-y-auto p-4 dark:divide-gray-700/50">
            {cart.length === 0 ? (
              <div className="flex h-full flex-col items-center justify-center py-16 text-center text-gray-500">
                <ShoppingCart size={40} className="mb-2 stroke-1 text-gray-300" />
                <p className="text-sm font-medium">Cart is empty</p>
                <p className="text-xs text-gray-500">Select items from the catalog</p>
              </div>
            ) : (
              cart.map((item) => (
                <div key={item.product.id} className="flex items-center justify-between gap-2 pt-2.5 first:pt-0">
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-xs font-semibold text-gray-900 dark:text-gray-100">
                      {item.product.name}
                    </p>
                    <p className="text-[11px] text-gray-500">
                      {formatCurrency(item.product.sellingPrice)} — {item.quantity}
                    </p>
                  </div>
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      onClick={() => updateQuantity(item.product.id, -1)}
                      className="flex h-6 w-6 items-center justify-center rounded bg-gray-100 text-gray-600 hover:bg-gray-200 dark:bg-gray-700 dark:text-gray-300"
                    >
                      <Minus size={12} />
                    </button>
                    <span className="w-7 text-center font-mono text-xs font-bold text-gray-800 dark:text-gray-200">
                      {item.quantity}
                    </span>
                    <button
                      type="button"
                      onClick={() => updateQuantity(item.product.id, 1)}
                      className="flex h-6 w-6 items-center justify-center rounded bg-gray-100 text-gray-600 hover:bg-gray-200 dark:bg-gray-700 dark:text-gray-300"
                    >
                      <Plus size={12} />
                    </button>
                  </div>
                  <span className="w-16 text-right text-xs font-semibold text-gray-900 dark:text-gray-100">
                    {formatCurrency(item.product.sellingPrice * item.quantity)}
                  </span>
                  <button
                    type="button"
                    onClick={() => removeFromCart(item.product.id)}
                    className="p-1 text-gray-500 hover:text-red-500"
                    title={locale === 'am-ET' ? t('common.delete') : 'Remove item'}
                  >
                    <Trash2 size={13} />
                  </button>
                </div>
              ))
            )}
          </div>

          <div className="space-y-2.5 border-t border-gray-200 bg-gray-50/50 p-4 dark:border-gray-700 dark:bg-gray-800/50">
            <div className="flex justify-between text-xs text-gray-600 dark:text-gray-500">
              <span>Subtotal</span>
              <span className="font-medium text-gray-900 dark:text-gray-100">{formatCurrency(subtotal)}</span>
            </div>

            <div className="flex items-center justify-between text-xs">
              <span className="text-gray-600 dark:text-gray-500">Discount (%)</span>
              <div className="flex items-center gap-1">
                {[0, 5, 10, 15].map((discount) => {
                  const exceedsLimit = discount > maxDiscountPercent;
                  return (
                    <button
                      key={discount}
                      type="button"
                      disabled={exceedsLimit}
                      title={exceedsLimit ? `Exceeds authorized discount limit (${maxDiscountPercent}%)` : undefined}
                      onClick={() => setDiscountPercent(discount)}
                      className={`rounded px-1.5 py-0.5 text-[10px] font-bold ${
                        exceedsLimit
                          ? "cursor-not-allowed bg-gray-100 text-gray-500 dark:bg-gray-800"
                          : discountPercent === discount
                            ? "bg-blue-600 text-white"
                            : "bg-gray-200 text-gray-600 dark:bg-gray-700"
                      }`}
                    >
                      {discount}%
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="flex items-center justify-between text-xs text-gray-600 dark:text-gray-500">
              <span>
                {context?.taxEnabled
                  ? `VAT (${Math.round(taxRate * 100)}%)`
                  : "VAT disabled by organization"}
              </span>
              <span className="font-medium">{formatCurrency(taxAmount)}</span>
            </div>

            <div className="flex items-baseline justify-between border-t border-gray-200 pt-2 dark:border-gray-700">
              <span className="text-sm font-bold text-gray-900 dark:text-gray-100">Payable Total</span>
              <span className="text-xl font-extrabold text-blue-600 dark:text-blue-400">
                {formatCurrency(total)}
              </span>
            </div>

            <div className="grid grid-cols-3 gap-1.5 pt-1">
              {([{ id: "cash", label: "Cash", icon: Banknote }, { id: "bank", label: "Bank", icon: CreditCard }, ...(chapaEnabled && canCreatePayment ? [{ id: "chapa", label: "Chapa", icon: CreditCard }] : [])] as Array<{ id: PaymentMethod; label: string; icon: typeof Banknote }>).map((method) => {
                const Icon = method.icon;
                return (
                  <button
                    key={method.id}
                    type="button"
                    onClick={() => setPaymentMethod(method.id)}
                    className={`flex items-center justify-center gap-1 rounded-lg border px-2 py-1.5 text-xs font-semibold transition-all ${
                      paymentMethod === method.id
                        ? "border-blue-600 bg-blue-600 text-white shadow-sm"
                        : "border-gray-200 bg-white text-gray-700 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-300"
                    }`}
                  >
                    <Icon size={14} />
                    {method.label}
                  </button>
                );
              })}
            </div>

            {paymentMethod === "cash" && (
              <div className="flex items-center gap-2 pt-1">
                <Input
                  type="number"
                  min="0"
                  step="0.01"
                  placeholder="Cash given (ETB)"
                  value={tenderedAmount}
                  onChange={(event) => setTenderedAmount(event.target.value)}
                  className="h-8 text-xs"
                />
                {tendered >= total && total > 0 && (
                  <div className="whitespace-nowrap text-right">
                    <span className="block text-[10px] text-gray-500">Change:</span>
                    <span className="text-xs font-bold text-emerald-600">{formatCurrency(change)}</span>
                  </div>
                )}
              </div>
            )}

            {paymentMethod === "chapa" && (
              <div className="space-y-2 pt-1" data-testid="chapa-customer-details">
                <p className="text-[11px] text-gray-600 dark:text-gray-300">
                  Chapa hosted checkout · {formatCurrency(total)} · {context?.currency ?? "ETB"}
                </p>
                <Input
                  type="text"
                  placeholder="Customer name"
                  aria-label="Chapa customer name"
                  value={customerName}
                  onChange={(event) => setCustomerName(event.target.value)}
                  className="h-8 text-xs"
                />
                <Input
                  type="tel"
                  placeholder="Customer phone (09XXXXXXXX or 07XXXXXXXX)"
                  aria-label="Chapa customer phone"
                  value={chapaPhone}
                  onChange={(event) => setChapaPhone(event.target.value)}
                  className="h-8 text-xs"
                />
                <Input
                  type="email"
                  placeholder="Customer email (optional)"
                  aria-label="Chapa customer email"
                  value={chapaEmail}
                  onChange={(event) => setChapaEmail(event.target.value)}
                  className="h-8 text-xs"
                />
                <p className="text-[10px] text-gray-500">
                  Continue to Chapa to pay from customer mobile/bank; verified funds settle automatically to your configured Chapa merchant account.
                </p>
              </div>
            )}

            <Button
              onClick={handleCheckout}
              disabled={
                cart.length === 0 || submitting || !canCreateSale || !context || Boolean(contextError)
              }
              className="w-full gap-2 py-2.5 text-sm font-bold shadow-md"
            >
              <CheckCircle size={16} />
              {submitting
                ? "Completing Sale..."
                : !canCreateSale
                  ? "Permission Required (SALE_CREATE)"
                  : contextError
                    ? "POS Context Unavailable"
                    : paymentMethod === "chapa" && pendingChapa?.status === "PENDING" && !pendingChapa.txRef && !pendingChapa.checkoutUrl
                      ? "Resolve Chapa Checkout"
                    : `Complete Sale (${formatCurrency(total)})`}
            </Button>
          </div>
        </div>
      </div>

      <Modal
        open={Boolean(receiptOrder)}
        onClose={() => setReceiptOrder(null)}
        title="Saved Sales Order"
        size="md"
      >
        {receiptOrder && (
          <div className="space-y-4 font-mono text-xs">
            <div className="space-y-1 border-b pb-3 text-center">
              <h2 className="font-sans text-base font-bold">StockFlow Trading PLC</h2>
              <p className="text-gray-500">{receiptOrder.organizationName ?? "Organization"}</p>
              <p className="text-gray-500">Ref: {receiptOrder.reference}</p>
              <p className="text-gray-500">{new Date(receiptOrder.date).toLocaleString()}</p>
            </div>
            <div className="space-y-1">
              <div className="flex justify-between">
                <span className="text-gray-500">Selling Branch:</span>
                <span className="font-sans font-bold">{receiptOrder.branchName ?? "—"}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-gray-500">Selling Warehouse:</span>
                <span className="font-sans font-bold">{receiptOrder.warehouseName ?? "—"}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-gray-500">Cashier:</span>
                <span className="font-sans font-bold">{receiptOrder.cashierName ?? "—"}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-gray-500">Customer:</span>
                <span className="font-sans font-bold">{receiptOrder.customerName}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-gray-500">Payment:</span>
                <span className="font-bold uppercase">
                  {receiptOrder.paymentMethod} ({receiptOrder.paymentStatus ?? "PAID"})
                </span>
              </div>
            </div>
            <div className="space-y-1.5 border-y py-2">
              {receiptOrder.items.map((item, idx) => (
                <div key={idx} className="flex justify-between gap-3">
                  <span className="max-w-[200px] truncate">
                    {item.name} — {item.quantity}
                  </span>
                  <span>{formatCurrency(item.total)}</span>
                </div>
              ))}
            </div>
            <div className="space-y-1 pt-1">
              <div className="flex justify-between text-gray-600">
                <span>Subtotal:</span><span>{formatCurrency(receiptOrder.subtotal)}</span>
              </div>
              {receiptOrder.discountAmount > 0 && (
                <div className="flex justify-between text-emerald-600">
                  <span>Discount:</span><span>-{formatCurrency(receiptOrder.discountAmount)}</span>
                </div>
              )}
              {receiptOrder.taxAmount > 0 && (
                <div className="flex justify-between text-gray-600">
                  <span>VAT:</span><span>{formatCurrency(receiptOrder.taxAmount)}</span>
                </div>
              )}
              <div className="flex justify-between border-t pt-1 font-sans text-sm font-bold">
                <span>TOTAL:</span><span>{formatCurrency(receiptOrder.total)}</span>
              </div>
              {receiptOrder.paymentMethod === "cash" && receiptOrder.change > 0 && (
                <div className="flex justify-between pt-1 text-emerald-600">
                  <span>Change Given:</span><span>{formatCurrency(receiptOrder.change)}</span>
                </div>
              )}
            </div>
            <div className="border-t pt-4 text-center font-sans text-[11px] text-gray-500">
              Thank you for your business!
            </div>
            <div className="flex gap-2 pt-2 font-sans">
              {receiptOrder.id != null && (
                <Button
                  variant="outline"
                  className="flex-1"
                  type="button"
                  onClick={() => {
                    // Let the route transition unmount the receipt modal. Closing
                    // it first can race the App Router transition under slow
                    // devices and leave the cashier on an empty POS screen.
                    router.push(`/sales/${receiptOrder.id}`);
                  }}
                >
                  View Order
                </Button>
              )}
              <Button variant="outline" className="flex-1" onClick={() => window.print()}>
                Print Receipt
              </Button>
              <Button className="flex-1" onClick={() => setReceiptOrder(null)}>
                New Transaction
              </Button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
