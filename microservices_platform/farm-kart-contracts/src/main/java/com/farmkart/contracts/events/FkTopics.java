package com.farmkart.contracts.events;

/**
 * Central registry of all Kafka topic names used across the platform.
 *
 * <p>Every microservice that produces or consumes messages must reference
 * these constants to guarantee topic name consistency.</p>
 *
 * <p>The registry is split into <b>live</b> topics (a producer and/or consumer
 * exists in code today — see {@code docs/architecture/EVENT_COMMUNICATION.md}
 * for the ownership matrix) and <b>reserved</b> topics (named here so the
 * naming scheme stays coherent, but not yet wired). Before publishing to a
 * reserved topic, add the event contract, move the constant into the live
 * section, and record the owner in the ownership matrix.</p>
 */
public final class FkTopics {

    private FkTopics() {}

    // ════════════════════════════════════════════════════════════════════════
    // LIVE TOPICS — produced/consumed by running code
    // ════════════════════════════════════════════════════════════════════════

    // ── User / Auth (owner: core app — auth) ─────────────────────────────────
    public static final String USER_REGISTERED      = "farmkart.user.registered";

    // ── Farmer (owner: core app — farmer context) ────────────────────────────
    public static final String FARMER_CREATED       = "farmkart.farmer.created";
    public static final String FARMER_VERIFIED      = "farmkart.farmer.verified";

    // ── Buyer (owner: core app — buyer context) ──────────────────────────────
    public static final String BUYER_CREATED        = "farmkart.buyer.created";

    // ── Product Catalog (owner: core app — product_catalog context) ──────────
    public static final String CROP_LISTED          = "farmkart.crop.listed";

    // ── Order (owner: core app — ordering) ───────────────────────────────────
    public static final String ORDER_CREATED        = "farmkart.order.created";
    public static final String ORDER_CANCELLED      = "farmkart.order.cancelled";

    // ── Payment (owner: core app — payments) ─────────────────────────────────
    public static final String PAYMENT_SUCCESS      = "farmkart.payment.success";
    public static final String PAYMENT_FAILED       = "farmkart.payment.failed";

    // ── Logistics (owner: core app — logistics context) ──────────────────────
    public static final String SHIPMENT_CREATED     = "farmkart.shipment.created";
    public static final String SHIPMENT_DELIVERED   = "farmkart.shipment.delivered";

    // ── Warehouse (owner: core app — warehouse context) ──────────────────────
    public static final String WAREHOUSE_BOOKED     = "farmkart.warehouse.booked";
    public static final String WAREHOUSE_LIVE_LOCATION = "farmkart.warehouse.live.location";

    // ── Market Price (owner: core app — market_price context) ────────────────
    public static final String PRICE_UPDATED        = "farmkart.market.price.updated";

    // ── Sheet Upload (owner: core app — sheet ingestion) ─────────────────────
    public static final String SHEET_UPLOADED       = "farmkart.sheet.uploaded";

    // ── Notification (owner: notification service; others publish requests) ──
    public static final String NOTIFICATION_TRIGGERED = "farmkart.notification.triggered";

    // ════════════════════════════════════════════════════════════════════════
    // RESERVED TOPICS — named, but no producer/consumer in code yet
    // ════════════════════════════════════════════════════════════════════════

    // ── User / Auth (future owner: core app — auth) ──────────────────────────
    public static final String USER_ROLE_CHANGED    = "farmkart.user.role.changed";

    // ── Farmer (future owner: core app — farmer context) ─────────────────────
    public static final String FARM_UPDATED         = "farmkart.farm.updated";

    // ── Product Catalog (future owner: core app — product_catalog context) ───
    public static final String CROP_UPDATED         = "farmkart.crop.updated";
    public static final String CROP_DELISTED        = "farmkart.crop.delisted";

    // ── Order (future owner: core app — ordering) ────────────────────────────
    public static final String ORDER_CONFIRMED      = "farmkart.order.confirmed";
    public static final String ORDER_DELIVERED      = "farmkart.order.delivered";

    // ── Payment (future owner: core app — payments) ──────────────────────────
    public static final String PAYMENT_INITIATED    = "farmkart.payment.initiated";
    public static final String SETTLEMENT_COMPLETED = "farmkart.payment.settlement.completed";

    // ── Logistics (future owner: core app — logistics context) ───────────────
    public static final String SHIPMENT_PICKED_UP   = "farmkart.shipment.picked_up";

    // ── Warehouse (future owner: core app — warehouse context) ───────────────
    public static final String WAREHOUSE_RELEASED   = "farmkart.warehouse.released";

    // ── Media (future owner: core app — media ingestion) ─────────────────────
    public static final String MEDIA_UPLOADED       = "farmkart.media.uploaded";

    // ── Insurance / Loans (future owner: core app — ai_advisory context) ─────
    public static final String INSURANCE_REQUESTED  = "farmkart.insurance.requested";
    public static final String LOAN_REQUESTED       = "farmkart.loan.requested";

    // ── Admin / Audit (future owner: core app — admin context) ───────────────
    public static final String AUDIT_LOG_CREATED    = "farmkart.audit.log.created";

    // ── AI Agent (future owner: agent service) ───────────────────────────────
    public static final String AGENT_TASK_CREATED   = "farmkart.agent.task.created";
    public static final String AGENT_TASK_COMPLETED = "farmkart.agent.task.completed";
}
