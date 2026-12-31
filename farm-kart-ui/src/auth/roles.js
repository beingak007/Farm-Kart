/**
 * The single place the UI knows about roles — mirrors the backend
 * UserRoleEnum and FkApiRoleRegistry. Screens ask capability questions
 * (isFarmSide, isYardSide, …) instead of hardcoding role arrays.
 *
 * Only the real domain roles exist (FARM-034): MASTER_ADMIN, FARMER,
 * YARD_OWNER, WAREHOUSE_OWNER, BUYER. The backend migrates legacy alias
 * accounts to these on upgrade.
 */
export const ROLES = Object.freeze({
  MASTER_ADMIN: 'MASTER_ADMIN',
  FARMER: 'FARMER',
  YARD_OWNER: 'YARD_OWNER',
  WAREHOUSE_OWNER: 'WAREHOUSE_OWNER',
  BUYER: 'BUYER',
});

export const isAdmin = (role) => role === ROLES.MASTER_ADMIN;
export const isFarmSide = (role) => role === ROLES.FARMER;
export const isYardSide = (role) => role === ROLES.YARD_OWNER;
export const isWarehouseOwner = (role) => role === ROLES.WAREHOUSE_OWNER;

export const canManageFarm = (role) => isAdmin(role) || isFarmSide(role);
export const canSeeWarehouses = (role) =>
  isAdmin(role) || isWarehouseOwner(role) || isFarmSide(role) || isYardSide(role);
export const canUseYardRequests = (role) => isAdmin(role) || isFarmSide(role) || isYardSide(role);
export const canUploadSheets = (role) => isAdmin(role) || isFarmSide(role);

/** Display names — what people are actually called in the UI, never raw enum codes. */
const ROLE_LABELS = Object.freeze({
  [ROLES.MASTER_ADMIN]: 'Admin',
  [ROLES.FARMER]: 'Farmer',
  [ROLES.YARD_OWNER]: 'Yard owner',
  [ROLES.WAREHOUSE_OWNER]: 'Warehouse owner',
  [ROLES.BUYER]: 'Buyer',
});

export const roleLabel = (role) => ROLE_LABELS[role] ?? '';
