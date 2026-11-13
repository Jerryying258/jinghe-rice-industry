package com.jinghe.rice.shared.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OrderStateMachineTest {
    @Test
    fun `inventory is reserved only after payment stage begins`() {
        assertTrue(OrderStateMachine.canMerchantAccept(OrderStatus.PENDING_ACCEPT))
        assertFalse(OrderStateMachine.canMerchantAccept(OrderStatus.PENDING_PAYMENT))
    }

    @Test
    fun `customer cannot cancel after declaring payment`() {
        assertTrue(OrderStateMachine.canCustomerRequestCancel(OrderStatus.PENDING_PAYMENT))
        assertFalse(OrderStateMachine.canCustomerRequestCancel(OrderStatus.PENDING_CONFIRM))
        assertFalse(OrderStateMachine.canCustomerCancel(OrderStatus.PENDING_CONFIRM))
    }

    @Test
    fun `refund is a single completed-order action`() {
        assertTrue(OrderStateMachine.canRefund(OrderStatus.COMPLETED, false))
        assertFalse(OrderStateMachine.canRefund(OrderStatus.COMPLETED, true))
        assertFalse(OrderStateMachine.canRefund(OrderStatus.PENDING_CONFIRM, false))
    }
}
