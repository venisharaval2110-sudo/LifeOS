#include <stdio.h>
#include <stdlib.h>
struct node {
    int data; //Data part
    struct node *next; //Address part
}
struct node *head;

void createList();
void reverseList();
void displayList();


void main()
{
    createList();
    printf("\nData in the list \n");
    displayList();
    reverseList();
    printf("\nData in the list\n");
    displayList();

}

void createList() {
    struct node *p, *q;
    int i, no, element;
    printf("\nEnter number of nodes you want to create: ");
    scanf("%d", &no);
        for(i = 0; i < no; i++) {
        printf("Enter element: ");
        scanf("%d", &element);
        q = (struct node *)malloc(sizeof(struct node));
        q->data = element;
        q->next = NULL;
        if(head == NULL) {
            head = q;  
        } 
	else
	 {
            p = head;
            while(p->next != NULL) {
                p = p->next;  
            }
            p->next = q;  // Link new node at the end
        }
    }
}

void reverseList()
{
    struct node *prevNode, *curNode;

    if(head != NULL)
    {
        prevNode = head;
        curNode = head->next;
        head = head->next;

        prevNode->next = NULL; // Make first node as last node

        while(head != NULL)
        {
            head = head->next;
            curNode->next = prevNode;

            prevNode = curNode;
            curNode = head;
        }

        head = prevNode; // Make last node as head

        printf("SUCCESSFULLY REVERSED LIST\n");
    }
}

void displayList()
{
    struct node *temp;
    if(head == NULL)
    {
        printf("List is empty.");
    }
    else
    {
        temp = head;
        while(temp != NULL)
        {
            printf("Data = %d\n", temp->data); // Print the data of current node
            temp = temp->next;                 // Move to next node
        }
    }
}