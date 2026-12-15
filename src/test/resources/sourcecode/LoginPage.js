const { expect } = require('@playwright/test');
const config = require('../config/config');

class LoginPage {

    constructor(page) {
        this.page = page;

        this.username = page.locator("input[name='username']");
        this.password = page.locator("input[name='password']");
        this.loginButton = page.locator("input[value='Log In']");
        this.logoutLink = page.locator("text=Log Out");
    }

    async launchApplication() {
        await this.page.goto(config.url);

        await this.page.waitForLoadState('domcontentloaded');

        await expect(this.username).toBeVisible();
    }

    async enterUsername(username) {
        await expect(this.username).toBeVisible();
        await this.username.fill(username);
    }

    async enterPassword(password) {
        await expect(this.password).toBeVisible();
        await this.password.fill(password);
    }

    async clickLogin() {
        await expect(this.loginButton).toBeEnabled();
        await this.loginButton.click();

        await this.page.waitForLoadState('networkidle');
    }

    async login(username, password) {
        await this.enterUsername(username);
        await this.enterPassword(password);
        await this.clickLogin();
    }

    async verifyLogin() {
        await expect(this.logoutLink).toBeVisible();

        await expect(this.page).toHaveURL(/overview.htm/);
    }
}

module.exports = LoginPage;