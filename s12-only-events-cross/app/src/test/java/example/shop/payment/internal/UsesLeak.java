package example.shop.payment.internal;

import example.shop.checkout.internal.Leak;

/** Test-only class in payment that uses checkout's exposed internal class. */
class UsesLeak {

    Leak leak;
}
