Feature: Placing an order

  Scenario: An order can be read back with its total
    When a customer places an order of 990 cents
    Then the order's total is 990 cents

  Scenario: Another order is read back with its own total
    When a customer places an order of 1200 cents
    Then the order's total is 1200 cents
