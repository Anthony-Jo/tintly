import Metal
import Shared
import XCTest
@testable import Tintly

/// The Metal output of every filter against the shared CPU reference (`FilterReference`). The
/// Android device test makes the same comparison for OpenGL ES.
final class FilterRendererTests: XCTestCase {
    private let size = 256

    func testEveryFilterMatchesTheReference() throws {
        let renderer = try FilterRenderer()
        var input = [UInt8](repeating: 255, count: size * size * 4)
        for y in 0..<size {
            for x in 0..<size {
                let i = (y * size + x) * 4
                input[i] = UInt8((x * 7 + y * 3) % 256) // blue
                input[i + 1] = UInt8(y) // green
                input[i + 2] = UInt8(x) // red
            }
        }
        let texture = try XCTUnwrap(renderer.makeTexture(bgra: input, width: size, height: size))
        for spec in Filters.shared.all {
            let output = try XCTUnwrap(renderer.renderToBytes(texture, filterId: spec.id, width: size, height: size))
            var worst = 0
            for y in 0..<size {
                for x in 0..<size {
                    let i = (y * size + x) * 4
                    let expected = Int(FilterReference.shared.rgb(
                        filterId: spec.id, red: Int32(input[i + 2]), green: Int32(input[i + 1]), blue: Int32(input[i]),
                        u: (Double(x) + 0.5) / Double(size), v: (Double(y) + 0.5) / Double(size)))
                    worst = max(worst,
                                abs(expected >> 16 - Int(output[i + 2])),
                                abs(expected >> 8 & 0xFF - Int(output[i + 1])),
                                abs(expected & 0xFF - Int(output[i])))
                }
            }
            print("TintlyColour filter=\(spec.id) worst=\(worst)")
            XCTAssertLessThanOrEqual(worst, 1, spec.id)
        }
    }

    /// Four different pixels, so a flip, a mirror or swapped colours all show.
    func testPhotoKeepsRowAndColourOrderWithoutWaiting() throws {
        let renderer = try FilterRenderer()
        let bgra: [UInt8] = [
            0, 0, 255, 255, 0, 255, 0, 255, // red, green
            255, 0, 0, 255, 255, 255, 255, 255, // blue, white
        ]
        let source = try XCTUnwrap(renderer.makeTexture(bgra: bgra, width: 2, height: 2))
        let done = expectation(description: "photo")
        renderer.renderToBytes(source, filterId: "none", width: 2, height: 2, keepAlive: nil) { photo in
            XCTAssertEqual(photo.map { [UInt8]($0) }, bgra)
            done.fulfill()
        }
        wait(for: [done], timeout: 5)
    }

    func testPhotoIsThreeByFour() {
        XCTAssertTrue(CameraEngine.photoSize(sourceWidth: 1440, sourceHeight: 1920) == (1440, 1920))
        XCTAssertTrue(CameraEngine.photoSize(sourceWidth: 256, sourceHeight: 256) == (192, 256))
    }

    func testCentreCropKeepsProportions() throws {
        let renderer = try FilterRenderer()
        let wide = try XCTUnwrap(renderer.makeTexture(bgra: [UInt8](repeating: 0, count: 40 * 20 * 4), width: 40, height: 20))
        let square = try XCTUnwrap(renderer.makeTexture(bgra: [UInt8](repeating: 0, count: 20 * 20 * 4), width: 20, height: 20))
        XCTAssertEqual(FilterRenderer.centreCrop(source: wide, target: square), SIMD4<Float>(0.5, 1, 0.25, 0))
        XCTAssertEqual(FilterRenderer.centreCrop(source: square, target: square), SIMD4<Float>(1, 1, 0, 0))
    }
}
