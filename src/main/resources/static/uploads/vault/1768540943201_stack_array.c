#include <stdio.h>
#include <conio.h>
#include <stdlib.h>

#define MAX 10

int stack[MAX];
int top = -1;

void push(int value)
{
    if (top == MAX - 1)
    {
        printf("\nStack Overflow!");
        return;
    }

    top++;
    stack[top] = value;

    printf("\nValue pushed successfully!");
}

int pop()
{
    int item;

    if (top == -1)
    {
        printf("\nStack Underflow!");
        return -1;
    }

    item = stack[top];
    top--;

    return item;
}

void peek()
{
    if (top == -1)
    {
        printf("\nStack is empty!");
    }
    else
    {
        printf("\nTopmost element = %d", stack[top]);
    }
}

void display()
{
    if (top == -1)
    {
        printf("\nStack is empty!");
        return;
    }

    printf("\nStack elements:\n");
    for (int i = top; i >= 0; i--)
    {
        printf("%d\n", stack[i]);
    }
}

void main()
{
    int choice, value;
    clrscr();

    while (1)
    {
        printf("\n\n------ STACK MENU ------");
        printf("\n1. Push (Insert)");
        printf("\n2. Pop (Delete)");
        printf("\n3. Peek (Top element)");
        printf("\n4. Display");
        printf("\n5. Exit");

        printf("\nEnter your choice: ");
        scanf("%d", &choice);

        switch (choice)
        {
            case 1:
                printf("\nEnter value: ");
                scanf("%d", &value);
                push(value);
                break;

            case 2:
                value = pop();
                if (value != -1)
                    printf("\nPopped value = %d", value);
                break;

            case 3:
                peek();
                break;

            case 4:
                display();
                break;

            case 5:
                exit(0);

            default:
                printf("\nInvalid Choice!");
        }
    }

    getch();
}
