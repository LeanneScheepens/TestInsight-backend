const { Given, When, Then } = require('@cucumber/cucumber');
const LoginPage = require('../../pages/LoginPage');
const config = require('../../config/config');

let loginPage;

Given('User launches the Parabank application', async function () {
    loginPage = new LoginPage(this.page);
    await loginPage.launchApplication();
});

When('User enters username', async function () {
    await loginPage.enterUsername(config.username);
});

When('User enters password', async function () {
    await loginPage.enterPassword(config.password);
});

When('User clicks on Login button', async function () {
    await loginPage.clickLogin();
});

Then('User should be logged in successfully', async function () {
    await loginPage.verifyLogin();
});