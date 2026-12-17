import MetalKit
import SwiftUI

/// Exact pixel-for-pixel Metal port of the WebGL Auralis GLSL shader
/// (layered 2D simplex noise + crimson glow + analog film grain + radial vignette).
struct AuralisMetalBackground: NSViewRepresentable {
    var speed: Float = 0.3
    var grain: Float = 0.6

    func makeCoordinator() -> Renderer {
        Renderer(speed: speed, grain: grain)
    }

    func makeNSView(context: Context) -> MTKView {
        let mtkView = MTKView()
        mtkView.device = MTLCreateSystemDefaultDevice()
        mtkView.clearColor = MTLClearColor(red: 0.004, green: 0.004, blue: 0.012, alpha: 1.0)
        mtkView.preferredFramesPerSecond = 60
        mtkView.enableSetNeedsDisplay = false
        mtkView.isPaused = false
        mtkView.framebufferOnly = true
        context.coordinator.setup(mtkView: mtkView)
        mtkView.delegate = context.coordinator
        return mtkView
    }

    func updateNSView(_ nsView: MTKView, context: Context) {
        context.coordinator.speed = speed
        context.coordinator.grain = grain
    }

    final class Renderer: NSObject, MTKViewDelegate {
        var speed: Float
        var grain: Float
        private var commandQueue: MTLCommandQueue?
        private var pipelineState: MTLRenderPipelineState?
        private let startTime = CACurrentMediaTime()

        struct Uniforms {
            var resolution: SIMD2<Float>
            var time: Float
            var grain: Float
        }

        private static let mslSource = """
        #include <metal_stdlib>
        using namespace metal;

        struct Uniforms {
            float2 u_resolution;
            float u_time;
            float u_grain;
        };

        struct VertexOut {
            float4 position [[position]];
            float2 vUv;
        };

        vertex VertexOut auralis_vertex(uint vid [[vertex_id]]) {
            const float2 positions[4] = {
                float2(-1.0, -1.0),
                float2( 1.0, -1.0),
                float2(-1.0,  1.0),
                float2( 1.0,  1.0)
            };
            VertexOut out;
            float2 pos = positions[vid];
            out.position = float4(pos, 0.0, 1.0);
            out.vUv = pos * 0.5 + 0.5;
            return out;
        }

        float3 mod289_3(float3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
        float2 mod289_2(float2 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
        float3 permute(float3 x) { return mod289_3(((x * 34.0) + 1.0) * x); }

        float snoise(float2 v) {
            const float4 C = float4(0.211324865405187, 0.366025403784439, -0.577350269189626, 0.024390243902439);
            float2 i  = floor(v + dot(v, C.yy));
            float2 x0 = v - i + dot(i, C.xx);
            float2 i1 = (x0.x > x0.y) ? float2(1.0, 0.0) : float2(0.0, 1.0);
            float4 x12 = x0.xyxy + C.xxzz;
            x12.xy -= i1;
            i = mod289_2(i);
            float3 p = permute(permute(i.y + float3(0.0, i1.y, 1.0)) + i.x + float3(0.0, i1.x, 1.0));
            float3 m = max(0.5 - float3(dot(x0, x0), dot(x12.xy, x12.xy), dot(x12.zw, x12.zw)), 0.0);
            m = m * m;
            m = m * m;
            float3 x = 2.0 * fract(p * C.www) - 1.0;
            float3 h = abs(x) - 0.5;
            float3 ox = floor(x + 0.5);
            float3 a0 = x - ox;
            m *= 1.79284291400159 - 0.85373472095314 * (a0 * a0 + h * h);
            float3 g;
            g.x  = a0.x  * x0.x  + h.x  * x0.y;
            g.yz = a0.yz * x12.xz + h.yz * x12.yw;
            return 130.0 * dot(m, g);
        }

        fragment float4 auralis_fragment(VertexOut in [[stage_in]], constant Uniforms &u [[buffer(0)]]) {
            float2 uv = in.vUv;
            float ratio = u.u_resolution.x / max(u.u_resolution.y, 1.0);
            float2 p = uv * float2(ratio, 1.0);
            float t = u.u_time * 0.2;

            float n1 = snoise(p * 0.5 + t);
            float n2 = snoise(p * 0.9 - t * 0.5 + n1);

            float light = pow(abs(n2), 2.5) * 0.5;

            float3 col = float3(0.02, 0.01, 0.01);
            float3 c0 = float3(0.9372549, 0.2666667, 0.2666667); // #ef4444
            float3 c1 = float3(0.8627451, 0.1490196, 0.1490196); // #dc2626

            col += c0 * smoothstep(0.1, 1.0, n1) * 0.5;
            col += c1 * light;

            float grain = fract(sin(dot(uv, float2(12.9898, 78.233))) * 43758.5453 + u.u_time);
            col += (grain - 0.5) * u.u_grain * 0.5;

            float dist = length(uv - float2(0.5, 0.5));
            col *= smoothstep(1.2, 0.2, dist);

            return float4(clamp(col, 0.0, 1.0), 1.0);
        }
        """

        init(speed: Float, grain: Float) {
            self.speed = speed
            self.grain = grain
            super.init()
        }

        func setup(mtkView: MTKView) {
            guard let device = mtkView.device else { return }
            commandQueue = device.makeCommandQueue()
            do {
                let library = try device.makeLibrary(source: Self.mslSource, options: nil)
                let desc = MTLRenderPipelineDescriptor()
                desc.vertexFunction = library.makeFunction(name: "auralis_vertex")
                desc.fragmentFunction = library.makeFunction(name: "auralis_fragment")
                desc.colorAttachments[0].pixelFormat = mtkView.colorPixelFormat
                pipelineState = try device.makeRenderPipelineState(descriptor: desc)
            } catch {
                NSLog("AuralisMetalBackground shader error: \(error)")
            }
        }

        func mtkView(_ view: MTKView, drawableSizeWillChange size: CGSize) {}

        func draw(in view: MTKView) {
            guard let pipeline = pipelineState,
                  let queue = commandQueue,
                  let rpd = view.currentRenderPassDescriptor,
                  let drawable = view.currentDrawable,
                  let cmdBuf = queue.makeCommandBuffer(),
                  let enc = cmdBuf.makeRenderCommandEncoder(descriptor: rpd) else { return }

            let elapsed = Float(CACurrentMediaTime() - startTime) * speed
            var uniforms = Uniforms(
                resolution: SIMD2<Float>(Float(max(view.drawableSize.width, 1)), Float(max(view.drawableSize.height, 1))),
                time: elapsed,
                grain: grain
            )

            enc.setRenderPipelineState(pipeline)
            enc.setFragmentBytes(&uniforms, length: MemoryLayout<Uniforms>.stride, index: 0)
            enc.drawPrimitives(type: .triangleStrip, vertexStart: 0, vertexCount: 4)
            enc.endEncoding()

            cmdBuf.present(drawable)
            cmdBuf.commit()
        }
    }
}
