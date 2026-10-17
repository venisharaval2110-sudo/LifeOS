#include <stdio.h>
#include<conio.h>
void selectionSort(int arr[], int n)
{
  int i, j;
  int min, temp;

  for (i = 0; i < n-1; i++)
  {
    min = i;
    for (j = i+1; j < n; j++)
    {
      if (arr[j] < arr[min])
        min = j;
    }
    if(i!=min)
    {
         temp = arr[i];
         arr[i] = arr[min];
         arr[min] = temp;
    }     
  }
}

void main()
{
   int a[6]={13,8,2,21,1,11};
   int i;
   selectionSort(a,6);
   for(i=0;i<6;i++)
    printf("%d \t ",a[i]);

    getch();
}




