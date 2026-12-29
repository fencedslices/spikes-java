package example.shop.checkout.internal;

import example.annotations.PublicApi;

/** Test-only class in checkout's internal package, exposed through an annotation that carries @NamedInterface. */
@PublicApi
public class Leak {
}
