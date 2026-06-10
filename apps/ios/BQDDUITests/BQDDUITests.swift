import XCTest

final class BQDDUITests: XCTestCase {
    override func setUp() {
        continueAfterFailure = false
    }

    func testDirectMeasurementCalculatesMeanAndUc() {
        let app = XCUIApplication()
        app.launch()

        app.tabBars.buttons["直接"].tap()

        let instrumentError = app.textFields["direct.instrumentError"]
        XCTAssertTrue(instrumentError.waitForExistence(timeout: 5))
        replaceText(instrumentError, with: "0.5")

        app.buttons["direct.compute"].tap()

        let mean = app.staticTexts["direct.mean"]
        XCTAssertTrue(mean.waitForExistence(timeout: 5))

        let uc = app.staticTexts["direct.uc"]
        XCTAssertTrue(uc.waitForExistence(timeout: 5))
    }

    func testIndirectMeasurementComputesValue() {
        let app = XCUIApplication()
        app.launch()

        app.tabBars.buttons["间接"].tap()

        let compute = app.buttons["indirect.compute"]
        XCTAssertTrue(compute.waitForExistence(timeout: 5))
        compute.tap()

        let value = app.staticTexts["indirect.value"]
        XCTAssertTrue(value.waitForExistence(timeout: 5))
    }

    func testBatchAndRegressionComputeSeededValues() {
        let app = XCUIApplication()
        app.launch()

        app.tabBars.buttons["批量"].tap()

        let validate = app.buttons["batch.validate"]
        XCTAssertTrue(validate.waitForExistence(timeout: 5))
        validate.tap()

        let compute = app.buttons["batch.compute"]
        XCTAssertTrue(compute.waitForExistence(timeout: 5))
        compute.tap()

        let mean = app.staticTexts["batch.mean"]
        XCTAssertTrue(mean.waitForExistence(timeout: 5))

        let regression = app.buttons["regression.compute"]
        XCTAssertTrue(regression.waitForExistence(timeout: 5))
        regression.tap()

        let slope = app.staticTexts["regression.slope"]
        XCTAssertTrue(slope.waitForExistence(timeout: 5))
    }

    private func replaceText(_ element: XCUIElement, with text: String) {
        element.tap()
        let current = (element.value as? String) ?? ""
        if !current.isEmpty {
            element.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: current.count))
        }
        element.typeText(text)
    }
}
