#include <stdio.h>
#include<conio.h>

void bubbleSort(int arr[], int n)
{
   int i, j,temp;
   int swapped;
   for (i = 0; i < n-1; i++)
   {
     swapped = 0;
     for (j = 0; j < n-i-1; j++)
     {
        if (arr[j] > arr[j+1])
        {
           temp=arr[j];
           arr[j]=arr[j+1];
           arr[j+1]=temp;
           swapped = 1;
        }
     }
  // IF no two elements were swapped by inner loop, then break
     if (swapped == 0)
        break;
   }
}
void main()
{
    int a[5],i;
   printf("\n eneter the array of 5:");
   for(i=0;i<5;i++)
   scanf("%d",&a[i]);
   bubbleSort(a,5);
   printf("\n sorted aaray");
    for(i=0;i<5;i++)
    printf("%d \t",a[i]);
    getch();
}