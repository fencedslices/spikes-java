Feature: The scenario cleanup fails a scenario that breaks its rules

  Scenario: A scenario that changes a table the migrations filled
    When a currency is added

  Scenario: A scenario that leaves a publication open
    When a customer places an order of 990 cents

  Scenario: The scenario after the open publication
    When a customer places an order of 1200 cents
