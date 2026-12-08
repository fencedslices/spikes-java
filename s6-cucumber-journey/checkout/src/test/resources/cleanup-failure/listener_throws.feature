Feature: A listener throws, so a publication stays open

  Scenario: The scenario that leaves the publication open
    When a customer places an order of 990 cents

  Scenario: The next scenario
    When a customer places an order of 1200 cents
