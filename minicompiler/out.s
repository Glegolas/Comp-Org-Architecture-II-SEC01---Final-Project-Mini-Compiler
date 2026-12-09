.intel_syntax noprefix
.global main
main:
    push rbp
    mov rbp, rsp
    sub rsp, 16
    mov eax, 0
    mov ecx, 3
    add eax, ecx
    mov DWORD PTR [rbp-4], eax
    mov eax, 0
    mov ecx, 4
    add eax, ecx
    mov DWORD PTR [rbp-8], eax
    mov eax, DWORD PTR [rbp-4]
    leave
    ret
