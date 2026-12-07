package example.shop.payment;

import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

interface ChargeRepository extends CrudRepository<Charge, Long> {

    Optional<Charge> findByOrderId(long orderId);
}
