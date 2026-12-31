package com.farmkart.client.constants;

import com.farmkart.starter.common.enums.FkServiceNameEnum;

public final class FarmKartServiceConstants {

    public static final FkServiceNameEnum SERVICE_NAME = FkServiceNameEnum.FARM_KART;
    public static final String SERVICE_ORIGIN = SERVICE_NAME.getValue();
    public static final String KAFKA_CONSUMER_GROUP = "farmkart-backend";

    /** Dedicated group for the order↔payment saga consumer (independent offsets). */
    public static final String KAFKA_GROUP_ORDER_SAGA = "farmkart-order-saga";

    private FarmKartServiceConstants() {}
}
