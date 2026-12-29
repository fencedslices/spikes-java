Feature: Placing an order

  Scenario: An order can be read back with its total
    Given no order is left from an earlier scenario
    When a customer places an order of 990 cents
    Then the order's total is 990 cents

  Scenario: Another order is read back with its own total
    Given no order is left from an earlier scenario
    When a customer places an order of 1200 cents
    Then the order's total is 1200 cents
    And the currencies and the migration history are still there
