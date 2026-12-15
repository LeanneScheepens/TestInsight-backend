Feature: Parabank Login

  Background:
    Given User launches the Parabank application

  @Login
  Scenario: Verify successful login

    When User enters username
    And User enters password
    And User clicks on Login button
    Then User should be logged in successfully