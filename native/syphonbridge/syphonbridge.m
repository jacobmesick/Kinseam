// syphonbridge - Kinseam's Syphon server for the Mac (JNI library libsyphonbridge.dylib).
// The Mac twin of spoutbridge.dll's sender: Java hands over ARGB int pixels (top row first),
// we publish them as a Syphon server. Metal when the Mac has a Metal device, otherwise an
// OpenGL server on our own windowless context. Part of Kinseam. GPL v3.
//
// Orientation: Syphon's IOSurfaces follow OpenGL, the convention every OpenGL server and
// client has used since Syphon began (bottom row first in memory). Our pixels arrive top row
// first, so both paths publish flipped: the Metal server then looks exactly like an OpenGL
// one to every client.
//
// Syphon discovery runs on distributed notifications that arrive on the main run loop, so
// servers are created, renamed and released on the main thread (AppKit's, which AWT runs).
// Frames are published from the calling thread.

#import <AppKit/AppKit.h>
#import <Foundation/Foundation.h>
#import <Metal/Metal.h>
#import <OpenGL/OpenGL.h>
#import <OpenGL/gl3.h>
#import <Syphon/Syphon.h>
#include <jni.h>
#include <stdlib.h>
#include <string.h>

static NSString *lastError = @"";

static void setError(NSString *e) {
    @synchronized ([NSObject class]) {
        lastError = [e copy];
    }
}

static void onMain(dispatch_block_t b) {
    if ([NSThread isMainThread]) {
        b();
    } else {
        dispatch_sync(dispatch_get_main_queue(), b);
    }
}

@interface KinseamSyphon : NSObject
@property (strong) SyphonMetalServer *metal;
@property (strong) id<MTLDevice> device;
@property (strong) id<MTLCommandQueue> queue;
@property (strong) id<MTLTexture> texture;
@property (strong) SyphonOpenGLServer *gl;
@property (assign) CGLContextObj cgl;
@property (assign) GLuint glTex;
@property (assign) int w;
@property (assign) int h;
/** The person's "flip vertically" switch (for a client that shows the picture upside down) */
@property (assign) BOOL flip;
@end

@implementation KinseamSyphon
@end

static CGLContextObj makeContext(void) {
    CGLPixelFormatAttribute withAccel[] = {kCGLPFAOpenGLProfile, (CGLPixelFormatAttribute) kCGLOGLPVersion_3_2_Core,
        kCGLPFAAccelerated, kCGLPFAAllowOfflineRenderers, kCGLPFAColorSize, (CGLPixelFormatAttribute) 24,
        kCGLPFAAlphaSize, (CGLPixelFormatAttribute) 8, (CGLPixelFormatAttribute) 0};
    CGLPixelFormatAttribute anyRenderer[] = {kCGLPFAOpenGLProfile, (CGLPixelFormatAttribute) kCGLOGLPVersion_3_2_Core,
        kCGLPFAAllowOfflineRenderers, kCGLPFAColorSize, (CGLPixelFormatAttribute) 24,
        kCGLPFAAlphaSize, (CGLPixelFormatAttribute) 8, (CGLPixelFormatAttribute) 0};
    CGLPixelFormatObj pf = NULL;
    GLint n = 0;
    if (CGLChoosePixelFormat(withAccel, &pf, &n) != kCGLNoError || pf == NULL) {
        CGLChoosePixelFormat(anyRenderer, &pf, &n);
    }
    if (pf == NULL) {
        return NULL;
    }
    CGLContextObj ctx = NULL;
    CGLCreateContext(pf, NULL, &ctx);
    CGLDestroyPixelFormat(pf);
    return ctx;
}

// ------------------------------------------------------------------ plain C API

long sb_create(const char *name) {
    @autoreleasepool {
        __block KinseamSyphon *s = nil;
        NSString *n = [NSString stringWithUTF8String:name ? name : "Kinseam"];
        BOOL forceGL = getenv("SYPHONBRIDGE_FORCE_GL") != NULL;
        onMain(^{
            KinseamSyphon *k = [KinseamSyphon new];
            id<MTLDevice> dev = forceGL ? nil : MTLCreateSystemDefaultDevice();
            if (dev != nil) {
                k.device = dev;
                k.queue = [dev newCommandQueue];
                k.metal = [[SyphonMetalServer alloc] initWithName:n device:dev options:nil];
                if (k.metal != nil && k.queue != nil) {
                    s = k;
                    return;
                }
            }
            CGLContextObj ctx = makeContext();
            if (ctx == NULL) {
                setError(@"Syphon could not start: no Metal device and no OpenGL 3.2 context");
                return;
            }
            k.cgl = ctx;
            k.gl = [[SyphonOpenGLServer alloc] initWithName:n context:ctx options:nil];
            if (k.gl == nil) {
                CGLDestroyContext(ctx);
                setError(@"Syphon could not start its OpenGL server");
                return;
            }
            s = k;
        });
        if (s == nil) {
            return 0;
        }
        setError(@"");
        return (long) CFBridgingRetain(s);
    }
}

int sb_send(long handle, const uint32_t *argb, int w, int h) {
    if (handle == 0 || argb == NULL || w <= 0 || h <= 0) {
        setError(@"nothing to send");
        return 0;
    }
    @autoreleasepool {
        KinseamSyphon *s = (__bridge KinseamSyphon *) (void *) handle;
        // Java ARGB ints in memory (little-endian) are B, G, R, A bytes: BGRA8
        if (s.metal != nil) {
            if (s.texture == nil || s.w != w || s.h != h) {
                MTLTextureDescriptor *d = [MTLTextureDescriptor texture2DDescriptorWithPixelFormat:MTLPixelFormatBGRA8Unorm
                                                                                              width:w height:h mipmapped:NO];
                d.usage = MTLTextureUsageShaderRead;
                d.storageMode = s.device.hasUnifiedMemory ? MTLStorageModeShared : MTLStorageModeManaged;
                s.texture = [s.device newTextureWithDescriptor:d];
                s.w = w;
                s.h = h;
                if (s.texture == nil) {
                    setError(@"Syphon could not make a texture");
                    return 0;
                }
            }
            [s.texture replaceRegion:MTLRegionMake2D(0, 0, w, h) mipmapLevel:0 withBytes:argb bytesPerRow:(NSUInteger) w * 4];
            id<MTLCommandBuffer> cb = [s.queue commandBuffer];
            [s.metal publishFrameTexture:s.texture onCommandBuffer:cb imageRegion:NSMakeRect(0, 0, w, h) flipped:!s.flip];
            [cb commit];
            [cb waitUntilCompleted];   // the texture is rewritten next frame
            return 1;
        }
        if (s.gl != nil) {
            CGLContextObj prev = CGLGetCurrentContext();
            CGLSetCurrentContext(s.cgl);
            GLuint tex = s.glTex;
            if (tex == 0) {
                glGenTextures(1, &tex);
                s.glTex = tex;
            }
            glBindTexture(GL_TEXTURE_2D, tex);
            glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
            if (s.w != w || s.h != h) {
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, argb);
                s.w = w;
                s.h = h;
            } else {
                glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, argb);
            }
            glBindTexture(GL_TEXTURE_2D, 0);
            // our rows run top-down, OpenGL's bottom-up: publish flipped
            [s.gl publishFrameTexture:tex textureTarget:GL_TEXTURE_2D imageRegion:NSMakeRect(0, 0, w, h)
                    textureDimensions:NSMakeSize(w, h) flipped:!s.flip];
            glFlush();
            GLenum err = glGetError();
            CGLSetCurrentContext(prev);
            if (err != GL_NO_ERROR) {
                setError([NSString stringWithFormat:@"OpenGL error %u while sending", err]);
                return 0;
            }
            return 1;
        }
        setError(@"Syphon server is closed");
        return 0;
    }
}

void sb_set_flip(long handle, int flip) {
    if (handle != 0) {
        ((__bridge KinseamSyphon *) (void *) handle).flip = flip != 0;
    }
}

const char *sb_mode(long handle) {
    if (handle == 0) {
        return "none";
    }
    KinseamSyphon *s = (__bridge KinseamSyphon *) (void *) handle;
    return s.metal != nil ? "metal" : "opengl";
}

void sb_rename(long handle, const char *name) {
    if (handle == 0 || name == NULL) {
        return;
    }
    @autoreleasepool {
        KinseamSyphon *s = (__bridge KinseamSyphon *) (void *) handle;
        NSString *n = [NSString stringWithUTF8String:name];
        onMain(^{
            if (s.metal != nil) {
                s.metal.name = n;
            } else {
                s.gl.name = n;
            }
        });
    }
}

void sb_release(long handle) {
    if (handle == 0) {
        return;
    }
    @autoreleasepool {
        KinseamSyphon *s = (KinseamSyphon *) CFBridgingRelease((void *) handle);
        onMain(^{
            [s.metal stop];
            s.metal = nil;
            if (s.gl != nil) {
                CGLContextObj prev = CGLGetCurrentContext();
                CGLSetCurrentContext(s.cgl);
                GLuint tex = s.glTex;
                if (tex != 0) {
                    glDeleteTextures(1, &tex);
                }
                [s.gl stop];
                s.gl = nil;
                CGLSetCurrentContext(prev);
                CGLDestroyContext(s.cgl);
                s.cgl = NULL;
            }
            s.texture = nil;
        });
    }
}

const char *sb_last_error(void) {
    @synchronized ([NSObject class]) {
        return [lastError UTF8String];
    }
}

// ------------------------------------------------------------------ client (Syphon input)
// The Mac twin of spoutbridge.dll's receiver: find a Syphon server by name, read its frames
// back into ARGB ints (top row first) for Kinseam to show behind the canvas. Metal only:
// every Mac that runs macOS 12 has a Metal device.

@interface KinseamSyphonIn : NSObject
@property (copy) NSString *wanted;          // "" = the first server found
@property (strong) id<MTLDevice> device;
@property (strong) id<MTLCommandQueue> queue;
@property (strong) SyphonMetalClient *client;
@property (copy) NSString *connected;       // "App - Name" of the server we receive
@property (strong) id<MTLTexture> pending;  // a frame held back while Java resizes its buffer
@property (strong) id<MTLBuffer> buffer;
@property (assign) int w;
@property (assign) int h;
@end

@implementation KinseamSyphonIn
@end

static NSString *serverLabel(NSDictionary *d) {
    NSString *app = d[SyphonServerDescriptionAppNameKey] ?: @"";
    NSString *name = d[SyphonServerDescriptionNameKey] ?: @"";
    if (name.length == 0) {
        return app;
    }
    if (app.length == 0) {
        return name;
    }
    return [NSString stringWithFormat:@"%@ - %@", app, name];
}

/** Does this server answer to what the person typed or picked? ("" = any) */
static BOOL serverMatches(NSDictionary *d, NSString *wanted) {
    if (wanted.length == 0) {
        return YES;
    }
    NSString *app = d[SyphonServerDescriptionAppNameKey] ?: @"";
    NSString *name = d[SyphonServerDescriptionNameKey] ?: @"";
    return [serverLabel(d) caseInsensitiveCompare:wanted] == NSOrderedSame
        || (name.length > 0 && [name caseInsensitiveCompare:wanted] == NSOrderedSame)
        || [app caseInsensitiveCompare:wanted] == NSOrderedSame;
}

static NSArray *serverList(void) {
    __block NSArray *all = nil;
    onMain(^{
        all = [[SyphonServerDirectory sharedDirectory].servers copy];
    });
    return all ?: @[];
}

long sbr_create(const char *wanted) {
    @autoreleasepool {
        id<MTLDevice> dev = MTLCreateSystemDefaultDevice();
        if (dev == nil) {
            setError(@"Syphon input needs a Metal device");
            return 0;
        }
        KinseamSyphonIn *r = [KinseamSyphonIn new];
        r.wanted = [NSString stringWithUTF8String:wanted ? wanted : ""];
        r.device = dev;
        r.queue = [dev newCommandQueue];
        r.connected = @"";
        [SyphonServerDirectory sharedDirectory];   // start listening for servers now
        setError(@"");
        return (long) CFBridgingRetain(r);
    }
}

/** 0 no server, 1 new frame in out, 2 size changed (read width/height, call again), 3 no new frame */
int sbr_receive(long handle, uint32_t *out, int w, int h) {
    if (handle == 0) {
        return 0;
    }
    @autoreleasepool {
        KinseamSyphonIn *r = (__bridge KinseamSyphonIn *) (void *) handle;
        if (r.client == nil || !r.client.isValid) {
            [r.client stop];
            r.client = nil;
            r.connected = @"";
            NSDictionary *found = nil;
            // "" = the first server that is not Kinseam's own output (that would be a feedback loop)
            NSString *me = [NSRunningApplication currentApplication].localizedName ?: [NSProcessInfo processInfo].processName;
            for (NSDictionary *d in serverList()) {
                if (r.wanted.length == 0 && [d[SyphonServerDescriptionAppNameKey] isEqual:me]) {
                    continue;
                }
                if (serverMatches(d, r.wanted)) {
                    found = d;
                    break;
                }
            }
            if (found == nil) {
                return 0;
            }
            __block SyphonMetalClient *c = nil;
            id<MTLDevice> dev = r.device;
            onMain(^{
                c = [[SyphonMetalClient alloc] initWithServerDescription:found device:dev options:nil newFrameHandler:nil];
            });
            if (c == nil) {
                return 0;
            }
            r.client = c;
            r.connected = serverLabel(found);
        }
        id<MTLTexture> t = r.pending;
        r.pending = nil;
        if (t == nil) {
            if (!r.client.hasNewFrame) {
                return 3;
            }
            t = [r.client newFrameImage];
        }
        if (t == nil) {
            return 3;
        }
        int tw = (int) t.width, th = (int) t.height;
        if (tw != w || th != h || out == NULL) {
            r.w = tw;
            r.h = th;
            r.pending = t;
            return 2;
        }
        NSUInteger bytes = (NSUInteger) tw * th * 4;
        if (r.buffer == nil || r.buffer.length < bytes) {
            r.buffer = [r.device newBufferWithLength:bytes options:MTLResourceStorageModeShared];
        }
        id<MTLCommandBuffer> cb = [r.queue commandBuffer];
        id<MTLBlitCommandEncoder> bl = [cb blitCommandEncoder];
        [bl copyFromTexture:t sourceSlice:0 sourceLevel:0 sourceOrigin:MTLOriginMake(0, 0, 0) sourceSize:MTLSizeMake(tw, th, 1)
                   toBuffer:r.buffer destinationOffset:0 destinationBytesPerRow:(NSUInteger) tw * 4 destinationBytesPerImage:bytes];
        [bl endEncoding];
        [cb commit];
        [cb waitUntilCompleted];
        // Syphon surfaces are bottom row first (OpenGL's way); Java wants the top row first.
        // BGRA bytes are Java ARGB ints on a little-endian Mac.
        const uint8_t *src = (const uint8_t *) r.buffer.contents;
        for (int y = 0; y < th; y++) {
            memcpy(out + (size_t) y * tw, src + (size_t) (th - 1 - y) * tw * 4, (size_t) tw * 4);
        }
        return 1;
    }
}

int sbr_width(long handle) {
    return handle == 0 ? 0 : ((__bridge KinseamSyphonIn *) (void *) handle).w;
}

int sbr_height(long handle) {
    return handle == 0 ? 0 : ((__bridge KinseamSyphonIn *) (void *) handle).h;
}

void sbr_release(long handle) {
    if (handle == 0) {
        return;
    }
    @autoreleasepool {
        KinseamSyphonIn *r = (KinseamSyphonIn *) CFBridgingRelease((void *) handle);
        SyphonMetalClient *c = r.client;
        r.client = nil;
        r.pending = nil;
        onMain(^{
            [c stop];
        });
    }
}

// ------------------------------------------------------------------ JNI (org.alchemy.spout.SyphonBridge)

static char *utf(JNIEnv *env, jstring s) {
    if (s == NULL) {
        return NULL;
    }
    const char *c = (*env)->GetStringUTFChars(env, s, NULL);
    char *copy = strdup(c);
    (*env)->ReleaseStringUTFChars(env, s, c);
    return copy;
}

JNIEXPORT jlong JNICALL Java_org_alchemy_spout_SyphonBridge_create(JNIEnv *env, jclass cls, jstring name) {
    char *n = utf(env, name);
    long h = sb_create(n);
    free(n);
    return (jlong) h;
}

JNIEXPORT jboolean JNICALL Java_org_alchemy_spout_SyphonBridge_send(JNIEnv *env, jclass cls, jlong handle, jintArray px, jint w, jint h) {
    if (px == NULL || (*env)->GetArrayLength(env, px) < w * h) {
        setError(@"frame smaller than its size");
        return JNI_FALSE;
    }
    // Copy out first: publishing can wait on the GPU, which must not happen inside a critical section
    jint *data = (*env)->GetIntArrayElements(env, px, NULL);
    if (data == NULL) {
        return JNI_FALSE;
    }
    int ok = sb_send((long) handle, (const uint32_t *) data, w, h);
    (*env)->ReleaseIntArrayElements(env, px, data, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_org_alchemy_spout_SyphonBridge_rename(JNIEnv *env, jclass cls, jlong handle, jstring name) {
    char *n = utf(env, name);
    sb_rename((long) handle, n);
    free(n);
}

JNIEXPORT void JNICALL Java_org_alchemy_spout_SyphonBridge_release(JNIEnv *env, jclass cls, jlong handle) {
    sb_release((long) handle);
}

JNIEXPORT void JNICALL Java_org_alchemy_spout_SyphonBridge_setFlip(JNIEnv *env, jclass cls, jlong handle, jboolean flip) {
    sb_set_flip((long) handle, flip == JNI_TRUE);
}

JNIEXPORT jstring JNICALL Java_org_alchemy_spout_SyphonBridge_lastError(JNIEnv *env, jclass cls) {
    return (*env)->NewStringUTF(env, sb_last_error());
}

JNIEXPORT jstring JNICALL Java_org_alchemy_spout_SyphonBridge_mode(JNIEnv *env, jclass cls, jlong handle) {
    return (*env)->NewStringUTF(env, sb_mode((long) handle));
}

JNIEXPORT jlong JNICALL Java_org_alchemy_spout_SyphonBridge_rxCreate(JNIEnv *env, jclass cls, jstring name) {
    char *n = utf(env, name);
    long h = sbr_create(n);
    free(n);
    return (jlong) h;
}

JNIEXPORT jint JNICALL Java_org_alchemy_spout_SyphonBridge_rxReceive(JNIEnv *env, jclass cls, jlong handle, jintArray px, jint w, jint h) {
    if (px == NULL || w <= 0 || h <= 0 || (*env)->GetArrayLength(env, px) < w * h) {
        return sbr_receive((long) handle, NULL, 0, 0);
    }
    jint *data = (*env)->GetIntArrayElements(env, px, NULL);
    if (data == NULL) {
        return 3;
    }
    int r = sbr_receive((long) handle, (uint32_t *) data, w, h);
    (*env)->ReleaseIntArrayElements(env, px, data, r == 1 ? 0 : JNI_ABORT);
    return r;
}

JNIEXPORT jint JNICALL Java_org_alchemy_spout_SyphonBridge_rxWidth(JNIEnv *env, jclass cls, jlong handle) {
    return sbr_width((long) handle);
}

JNIEXPORT jint JNICALL Java_org_alchemy_spout_SyphonBridge_rxHeight(JNIEnv *env, jclass cls, jlong handle) {
    return sbr_height((long) handle);
}

JNIEXPORT jstring JNICALL Java_org_alchemy_spout_SyphonBridge_rxSenderName(JNIEnv *env, jclass cls, jlong handle) {
    if (handle == 0) {
        return (*env)->NewStringUTF(env, "");
    }
    @autoreleasepool {
        NSString *n = ((__bridge KinseamSyphonIn *) (void *) handle).connected ?: @"";
        return (*env)->NewStringUTF(env, n.UTF8String);
    }
}

JNIEXPORT jobjectArray JNICALL Java_org_alchemy_spout_SyphonBridge_servers(JNIEnv *env, jclass cls) {
    @autoreleasepool {
        NSArray *all = serverList();
        jclass str = (*env)->FindClass(env, "java/lang/String");
        jobjectArray a = (*env)->NewObjectArray(env, (jsize) all.count, str, NULL);
        for (NSUInteger i = 0; i < all.count; i++) {
            jstring js = (*env)->NewStringUTF(env, serverLabel(all[i]).UTF8String);
            (*env)->SetObjectArrayElement(env, a, (jsize) i, js);
            (*env)->DeleteLocalRef(env, js);
        }
        return a;
    }
}

JNIEXPORT void JNICALL Java_org_alchemy_spout_SyphonBridge_rxRelease(JNIEnv *env, jclass cls, jlong handle) {
    sbr_release((long) handle);
}
