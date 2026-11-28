.intel_syntax noprefix
.globl main
main:
    push rbp
    mov rbp, rsp
    sub rsp, 16
    mov eax, 5
    mov DWORD PTR [rbp-4], eax
    mov eax, DWORD PTR [rbp-4]
    imul eax, 2
    sub eax, 3
    mov DWORD PTR [rbp-8], eax
    mov eax, DWORD PTR [rbp-8]
    add eax, 5
    mov DWORD PTR [rbp-12], eax
    mov eax, 4
    mov DWORD PTR [rbp-4], eax
    mov eax, DWORD PTR [rbp-4]
    cmp eax, 3
    jne .L2
    mov eax, 1
    mov DWORD PTR [rbp-16], eax
    jmp .L1
.L2:
    mov eax, DWORD PTR [rbp-4]
    cmp eax, 5
    jge .L3
    mov eax, DWORD PTR [rbp-12]
    sub eax, 2
    mov DWORD PTR [rbp-16], eax
    jmp .L1
.L3:
    mov eax, 99
    mov DWORD PTR [rbp-16], eax
.L1:
    mov eax, DWORD PTR [rbp-16]
    leave
    ret
