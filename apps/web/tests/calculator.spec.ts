import { expect, test } from "@playwright/test";

test("calculates the seeded direct measurement", async ({ page }) => {
  await page.goto("/");
  await page.getByTestId("calculate-all").click();

  await expect(page.getByTestId("direct-mean")).toContainText("10");
  await expect(page.getByText("合成标准不确定度 uc")).toBeVisible();
  await expect(page.getByRole("img", { name: "散点图与回归线" })).toBeVisible();
});

test("opens batch workflow and keeps controls usable", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("button", { name: "批量计算" }).click();
  await page.getByRole("button", { name: "验证公式" }).click();
  await page.getByTestId("calculate-all").click();

  await expect(page.getByText("批量结果")).toBeVisible();
  await expect(page.getByText("有效行")).toBeVisible();
});
