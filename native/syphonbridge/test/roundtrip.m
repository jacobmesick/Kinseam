// roundtrip - Syphon client used by CI to check libsyphonbridge.dylib.
// Usage: roundtrip <server-name> <metal|opengl> <up|down>
// Finds the named server (within 10 s), receives one frame (within 5 s) and checks
// that it is 64x32 with the test pixel ARGB 0xFF3366CC at (10,5) seen upright ("up", top-left
// origin in the client's own convention) or at (10,26) ("down"), and pixel (40,20) transparent.
// Prints "ROUNDTRIP OK ..." or "ROUNDTRIP FAIL ...".
// Syphon's IOSurfaces follow OpenGL: an OpenGL client sees an upright server "up" and the raw
// Metal client sees it "down" (Metal apps flip it themselves).
#import <Foundation/Foundation.h>
#import <Metal/Metal.h>
#import <OpenGL/OpenGL.h>
#import <OpenGL/gl3.h>
#import <Syphon/Syphon.h>

static int fail(NSString *why) { printf("ROUNDTRIP FAIL %s\n", why.UTF8String); return 1; }

static BOOL near(int a, int b) { return abs(a - b) <= 2; }

static int testRow = 5;

// px: BGRA bytes, top-left origin, w*4 stride
static int check(const unsigned char *px, int w, int h, const char *mode) {
    long lit = 0; int fx = -1, fy = -1;
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
        const unsigned char *a = px + ((size_t)y * w + x) * 4;
        if (a[0] | a[1] | a[2] | a[3]) { lit++; if (fx < 0) { fx = x; fy = y; } }
    }
    printf("client=%s size=%dx%d non-empty pixels=%ld first at (%d,%d)\n", mode, w, h, lit, fx, fy);
    if (w != 64 || h != 32) return fail([NSString stringWithFormat:@"size %dx%d, wanted 64x32", w, h]);
    const unsigned char *p = px + (testRow * w + 10) * 4;
    if (!(near(p[0], 0xCC) && near(p[1], 0x66) && near(p[2], 0x33) && p[3] == 0xFF))
        return fail([NSString stringWithFormat:@"pixel (10,%d) = B%02X G%02X R%02X A%02X, wanted B CC G 66 R 33 A FF",
                     testRow, p[0], p[1], p[2], p[3]]);
    const unsigned char *q = px + (20 * w + 40) * 4;
    if (q[3] != 0) return fail([NSString stringWithFormat:@"pixel (40,20) alpha %02X, wanted 00", q[3]]);
    printf("ROUNDTRIP OK client=%s size=%dx%d\n", mode, w, h);
    return 0;
}

int main(int argc, const char *argv[]) {
    @autoreleasepool {
        if (argc < 4) return fail(@"usage: roundtrip <name> <metal|opengl> <up|down>");
        testRow = strcmp(argv[3], "down") == 0 ? 32 - 1 - 5 : 5;
        NSString *name = [NSString stringWithUTF8String:argv[1]];
        BOOL metal = strcmp(argv[2], "metal") == 0;
        NSDictionary *desc = nil;
        for (int i = 0; i < 200 && desc == nil; i++) {
            CFRunLoopRunInMode(kCFRunLoopDefaultMode, 0.05, false);
            NSArray *found = [[SyphonServerDirectory sharedDirectory] serversMatchingName:name appName:nil];
            if (found.count > 0) desc = found[0];
        }
        if (desc == nil) {
            NSMutableArray *all = [NSMutableArray array];
            for (NSDictionary *d in [SyphonServerDirectory sharedDirectory].servers)
                [all addObject:[NSString stringWithFormat:@"%@/%@", d[SyphonServerDescriptionAppNameKey], d[SyphonServerDescriptionNameKey]]];
            return fail([NSString stringWithFormat:@"server \"%@\" not found; servers: %@", name, all]);
        }
        printf("found %s / %s\n", [desc[SyphonServerDescriptionAppNameKey] UTF8String], [desc[SyphonServerDescriptionNameKey] UTF8String]);
        if (metal) {
            id<MTLDevice> dev = MTLCreateSystemDefaultDevice();
            if (dev == nil) return fail(@"no Metal device for the metal client");
            SyphonMetalClient *c = [[SyphonMetalClient alloc] initWithServerDescription:desc device:dev options:nil newFrameHandler:nil];
            id<MTLTexture> t = nil;
            for (int i = 0; i < 100 && t == nil; i++) {
                CFRunLoopRunInMode(kCFRunLoopDefaultMode, 0.05, false);
                if (c.hasNewFrame || i > 10) t = [c newFrameImage];
            }
            if (t == nil) return fail(@"no frame received (metal client)");
            int w = (int)t.width, h = (int)t.height;
            id<MTLBuffer> buf = [dev newBufferWithLength:(NSUInteger)w * h * 4 options:MTLResourceStorageModeShared];
            id<MTLCommandQueue> q = [dev newCommandQueue];
            id<MTLCommandBuffer> cb = [q commandBuffer];
            id<MTLBlitCommandEncoder> bl = [cb blitCommandEncoder];
            [bl copyFromTexture:t sourceSlice:0 sourceLevel:0 sourceOrigin:MTLOriginMake(0, 0, 0) sourceSize:MTLSizeMake(w, h, 1)
                       toBuffer:buf destinationOffset:0 destinationBytesPerRow:w * 4 destinationBytesPerImage:w * h * 4];
            [bl endEncoding];
            [cb commit];
            [cb waitUntilCompleted];
            int r = check(buf.contents, w, h, "metal");
            [c stop];
            return r;
        } else {
            CGLPixelFormatAttribute at[] = {kCGLPFAOpenGLProfile, (CGLPixelFormatAttribute) kCGLOGLPVersion_3_2_Core,
                kCGLPFAAllowOfflineRenderers, (CGLPixelFormatAttribute) 0};
            CGLPixelFormatObj pf = NULL; GLint n = 0;
            CGLChoosePixelFormat(at, &pf, &n);
            if (pf == NULL) return fail(@"no OpenGL pixel format for the opengl client");
            CGLContextObj ctx = NULL;
            CGLCreateContext(pf, NULL, &ctx);
            CGLDestroyPixelFormat(pf);
            if (ctx == NULL) return fail(@"no OpenGL context for the opengl client");
            CGLSetCurrentContext(ctx);
            SyphonOpenGLClient *c = [[SyphonOpenGLClient alloc] initWithServerDescription:desc context:ctx options:nil newFrameHandler:nil];
            SyphonOpenGLImage *img = nil;
            for (int i = 0; i < 100 && img == nil; i++) {
                CFRunLoopRunInMode(kCFRunLoopDefaultMode, 0.05, false);
                if (c.hasNewFrame || i > 40) img = [c newFrameImage];
            }
            printf("opengl client: valid=%d renderer=%s\n", c.isValid, (const char *)glGetString(GL_RENDERER));
            if (img == nil) return fail(@"no frame received (opengl client)");
            int w = (int)img.textureSize.width, h = (int)img.textureSize.height;
            GLuint fbo; glGenFramebuffers(1, &fbo);
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_RECTANGLE, img.textureName, 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) return fail(@"cannot read the received texture");
            NSMutableData *gl = [NSMutableData dataWithLength:(NSUInteger)w * h * 4];
            glReadPixels(0, 0, w, h, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, gl.mutableBytes);
            // GL rows are bottom-up: turn them into top-left order
            NSMutableData *td = [NSMutableData dataWithLength:gl.length];
            for (int y = 0; y < h; y++)
                memcpy((unsigned char *)td.mutableBytes + (size_t)y * w * 4, (const unsigned char *)gl.bytes + (size_t)(h - 1 - y) * w * 4, (size_t)w * 4);
            int r = check(td.bytes, w, h, "opengl");
            if (r != 0) {
                NSMutableData *gt = [NSMutableData dataWithLength:(NSUInteger)w * h * 4];
                glBindTexture(GL_TEXTURE_RECTANGLE, img.textureName);
                glGetTexImage(GL_TEXTURE_RECTANGLE, 0, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, gt.mutableBytes);
                printf("glGetTexImage (bottom-up) error=%u:\n", glGetError());
                check(gt.bytes, w, h, "opengl-gettex");
            }
            [c stop];
            return r;
        }
    }
}
