/**
 * The single place the UI knows about roles — mirrors the backend
 * UserRoleEnum and FkApiRoleRegistry. Screens ask capability questions
 * (isFarmSide, isYardSide, …) instead of hardcoding role arrays.
 *
 * FARMER / YARD_OWNER / WAREHOUSE_OWNER are the real domain roles;
 * SELLER, VENDOR and DISTRIBUTOR remain as legacy aliases of the
 * farm and yard sides so existing accounts keep working.
 */
export const ROLES = Object.freeze({
  MASTER_ADMIN: 'MASTER_ADMIN',
  ADMIN: 'ADMIN', // legacy alias of MASTER_ADMIN
  FARMER: 'FARMER',
  YARD_OWNER: 'YARD_OWNER',
  WAREHOUSE_OWNER: 'WAREHOUSE_OWNER',
  VENDOR: 'VENDOR',
  SELLER: 'SELLER',
  DISTRIBUTOR: 'DISTRIBUTOR',
  RESELLER: 'RESELLER',
  BUYER: 'BUYER',
  CUSTOMER: 'CUSTOMER',
});

const FARM_SIDE = new Set([ROLES.FARMER, ROLES.SELLER, ROLES.VENDOR, ROLES.RESELLER]);
const YARD_SIDE = new Set([ROLES.YARD_OWNER, ROLES.DISTRIBUTOR]);
const UPLOADERS = new Set([ROLES.FARMER, ROLES.SELLER, ROLES.VENDOR]);

export const isAdmin = (role) => role === ROLES.MASTER_ADMIN || role === ROLES.ADMIN;
export const isFarmSide = (role) => FARM_SIDE.has(role);
export const isYardSide = (role) => YARD_SIDE.has(role);
export const isWarehouseOwner = (role) => role === ROLES.WAREHOUSE_OWNER;

export const canManageFarm = (role) => isAdmin(role) || isFarmSide(role);
export const canSeeWarehouses = (role) =>
  isAdmin(role) || isWarehouseOwner(role) || isFarmSide(role) || isYardSide(role);
export const canUseYardRequests = (role) => isAdmin(role) || isFarmSide(role) || isYardSide(role);
export const canUploadSheets = (role) => isAdmin(role) || UPLOADERS.has(role);

/** Display names — what people are actually called in the UI, never raw enum codes. */
const ROLE_LABELS = Object.freeze({
  [ROLES.MASTER_ADMIN]: 'Admin',
  [ROLES.ADMIN]: 'Admin',
  [ROLES.FARMER]: 'Farmer',
  [ROLES.YARD_OWNER]: 'Yard owner',
  [ROLES.WAREHOUSE_OWNER]: 'Warehouse owner',
  [ROLES.VENDOR]: 'Farmer', // legacy farm-side alias
  [ROLES.SELLER]: 'Farmer', // legacy farm-side alias
  [ROLES.RESELLER]: 'Farmer', // legacy farm-side alias
  [ROLES.DISTRIBUTOR]: 'Yard owner', // legacy yard-side alias
  [ROLES.BUYER]: 'Buyer',
  [ROLES.CUSTOMER]: 'Buyer', // legacy buyer alias
});

export const roleLabel = (role) => ROLE_LABELS[role] ?? '';
