package com.farmkart.framework.client.enums;

/**
 * Where a view field renders on a card when the view's type is
 * {@link FkViewType#CARD} — the Airbnb-style anatomy: picture on top, title,
 * a muted subtitle, the price line, optional badge and rating, and small
 * footer metadata. A field with no slot simply doesn't appear on the card
 * (it may still be a column when the same view is rendered as a grid).
 */
public enum FkCardSlot {
    /** The card's picture (an IMAGE field; first URL is the cover). */
    IMAGE,
    /** Main heading, e.g. the product title. */
    TITLE,
    /** Muted line under the title, e.g. unit or category. */
    SUBTITLE,
    /** Emphasized price line. */
    PRICE,
    /** Small highlight chip, e.g. "Organic". */
    BADGE,
    /** Star/score indicator. */
    RATING,
    /** Longer text, clamped by the renderer. */
    DESCRIPTION,
    /** Small footer line, e.g. stock or distance. */
    META
}
