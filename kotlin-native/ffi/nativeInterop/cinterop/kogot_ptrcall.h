/*
 * ptrcall with the argument slots, the argument array and the return slot on the C stack, so that a call from Kotlin
 * allocates nothing. No state: safe from any thread and when the engine calls back into Kotlin.
 *
 * kogot_ptrcall_r<n>: returns what the engine wrote into a zeroed 8-byte slot (integers, double bits, bool in the low
 *                     byte, object pointers, 8-byte value builtins).
 * kogot_ptrcall_v<n>: the engine writes into r_ret, or r_ret is NULL for a void method.
 *
 * Every argument travels as an int64_t. The engine reads it through the address of its stack slot, unless bit i of
 * `pointers` is set: then a<i> already is the address of the value.
 */
#ifndef KOGOT_PTRCALL_H
#define KOGOT_PTRCALL_H

#include <stdint.h>
#include <gdextension_interface.h>

#define KOGOT_PTRCALL_MAX_ARGUMENTS 16

int64_t kogot_ptrcall_r0(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object);
void kogot_ptrcall_v0(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret);

int64_t kogot_ptrcall_r1(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0);
void kogot_ptrcall_v1(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0);

int64_t kogot_ptrcall_r2(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1);
void kogot_ptrcall_v2(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1);

int64_t kogot_ptrcall_r3(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2);
void kogot_ptrcall_v3(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2);

int64_t kogot_ptrcall_r4(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3);
void kogot_ptrcall_v4(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3);

int64_t kogot_ptrcall_r5(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4);
void kogot_ptrcall_v5(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4);

int64_t kogot_ptrcall_r6(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5);
void kogot_ptrcall_v6(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5);

int64_t kogot_ptrcall_r7(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6);
void kogot_ptrcall_v7(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6);

int64_t kogot_ptrcall_r8(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7);
void kogot_ptrcall_v8(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7);

int64_t kogot_ptrcall_r9(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8);
void kogot_ptrcall_v9(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8);

int64_t kogot_ptrcall_r10(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9);
void kogot_ptrcall_v10(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9);

int64_t kogot_ptrcall_r11(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10);
void kogot_ptrcall_v11(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10);

int64_t kogot_ptrcall_r12(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11);
void kogot_ptrcall_v12(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11);

int64_t kogot_ptrcall_r13(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12);
void kogot_ptrcall_v13(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12);

int64_t kogot_ptrcall_r14(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13);
void kogot_ptrcall_v14(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13);

int64_t kogot_ptrcall_r15(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13, int64_t a14);
void kogot_ptrcall_v15(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13, int64_t a14);

int64_t kogot_ptrcall_r16(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13, int64_t a14, int64_t a15);
void kogot_ptrcall_v16(GDExtensionInterfaceObjectMethodBindPtrcall ptrcall, GDExtensionMethodBindPtr method, GDExtensionObjectPtr object, void *r_ret, uint32_t pointers, int64_t a0, int64_t a1, int64_t a2, int64_t a3, int64_t a4, int64_t a5, int64_t a6, int64_t a7, int64_t a8, int64_t a9, int64_t a10, int64_t a11, int64_t a12, int64_t a13, int64_t a14, int64_t a15);

#endif
