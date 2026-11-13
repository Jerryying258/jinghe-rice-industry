package com.jinghe.rice.shared.model

object OrderStateMachine {
    fun canCustomerCancel(status: OrderStatus): Boolean = status == OrderStatus.PENDING_ACCEPT

    fun canCustomerRequestCancel(status: OrderStatus): Boolean = status == OrderStatus.PENDING_PAYMENT

    fun canMerchantAccept(status: OrderStatus): Boolean = status == OrderStatus.PENDING_ACCEPT

    fun canMerchantReject(status: OrderStatus): Boolean = status == OrderStatus.PENDING_ACCEPT

    fun canMerchantCancel(status: OrderStatus): Boolean = status == OrderStatus.PENDING_PAYMENT

    fun canDeclarePayment(status: OrderStatus): Boolean = status == OrderStatus.PENDING_PAYMENT

    fun canConfirmPayment(status: OrderStatus): Boolean = status == OrderStatus.PENDING_CONFIRM

    fun canRefund(status: OrderStatus, alreadyRefunded: Boolean): Boolean =
        status == OrderStatus.COMPLETED && !alreadyRefunded

    fun isUnfinished(status: OrderStatus): Boolean =
        status == OrderStatus.PENDING_ACCEPT ||
            status == OrderStatus.PENDING_PAYMENT ||
            status == OrderStatus.PENDING_CONFIRM
}
