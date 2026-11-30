.intel_syntax noprefix
.globl main
main:
    push rbp
    mov rbp, rsp
    sub rsp, 16
    mov eax, 0
    mov ecx, 5
    add eax, ecx
    mov ecx, 4
    mov edx, 3
    imul ecx, edx
    add eax, ecx
    mov ecx, 4
    sub eax, ecx
    mov DWORD PTR [rbp-4], eax
    mov eax, DWORD PTR [rbp-4]
    leave
    ret
