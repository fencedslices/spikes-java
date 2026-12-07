Feature: An order is placed and paid

  Scenario: Payment charges the order's total
    When a customer places an order of 4250 cents
    Then payment charges 4250 cents for that order
    And checkout published OrderPlaced for that order
    And an event published on the step's own thread is recorded for this scenario only
    And this scenario runs in the one shared application context

  Scenario: Each order is charged once
    When a customer places an order of 990 cents
    Then payment charges 990 cents for that order
    And checkout published OrderPlaced for that order
    And an event published on the step's own thread is recorded for this scenario only
