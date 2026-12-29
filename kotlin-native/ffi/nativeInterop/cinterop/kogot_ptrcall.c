#include "kogot_ptrcall.h"

#define KOGOT_ARG(i) \
    ((pointers >> (i)) & 1u ? (GDExtensionConstTypePtr)(intptr_t)a##i : (GDExtensionConstTypePtr)&a##i)

int64_t kogot_ptrcall_r0(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object) {
    int64_t ret = 0;
    ptrcall(method, object, 0, &ret);
    return ret;
}

void kogot_ptrcall_v0(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret) {
    ptrcall(method, object, 0, r_ret);
}

int64_t kogot_ptrcall_r1(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v1(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r2(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v2(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r3(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v3(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r4(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v4(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r5(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v5(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r6(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v6(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r7(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v7(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r8(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v8(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r9(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v9(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r10(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v10(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r11(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v11(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r12(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10), KOGOT_ARG(11)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v12(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10), KOGOT_ARG(11)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r13(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10), KOGOT_ARG(11), KOGOT_ARG(12)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v13(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10), KOGOT_ARG(11), KOGOT_ARG(12)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r14(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10), KOGOT_ARG(11), KOGOT_ARG(12), KOGOT_ARG(13)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v14(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10), KOGOT_ARG(11), KOGOT_ARG(12), KOGOT_ARG(13)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r15(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13, int64_t a14) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10), KOGOT_ARG(11), KOGOT_ARG(12), KOGOT_ARG(13), KOGOT_ARG(14)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v15(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13, int64_t a14) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10), KOGOT_ARG(11), KOGOT_ARG(12), KOGOT_ARG(13), KOGOT_ARG(14)};
    ptrcall(method, object, args, r_ret);
}

int64_t kogot_ptrcall_r16(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13, int64_t a14, int64_t a15) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10), KOGOT_ARG(11), KOGOT_ARG(12), KOGOT_ARG(13), KOGOT_ARG(14), KOGOT_ARG(15)};
    int64_t ret = 0;
    ptrcall(method, object, args, &ret);
    return ret;
}

void kogot_ptrcall_v16(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13, int64_t a14, int64_t a15) {
    const GDExtensionConstTypePtr args[] = {KOGOT_ARG(0), KOGOT_ARG(1), KOGOT_ARG(2), KOGOT_ARG(3), KOGOT_ARG(4), KOGOT_ARG(5), KOGOT_ARG(6), KOGOT_ARG(7), KOGOT_ARG(8), KOGOT_ARG(9), KOGOT_ARG(10), KOGOT_ARG(11), KOGOT_ARG(12), KOGOT_ARG(13), KOGOT_ARG(14), KOGOT_ARG(15)};
    ptrcall(method, object, args, r_ret);
}
