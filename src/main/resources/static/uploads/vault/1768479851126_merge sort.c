#include <stdio.h>
#include <conio.h>

void merge(int a[], int l, int m, int r)
{
    int i, j, k;
    int n1 = m - l + 1;
    int n2 = r - m;

    int left[20], right[20];

    // Copy left part
    for(i = 0; i < n1; i++)
        left[i] = a[l + i];

    // Copy right part
    for(j = 0; j < n2; j++)
        right[j] = a[m + 1 + j];

    i = 0;
    j = 0;
    k = l;

    // Merge two sorted parts
    while(i < n1 && j < n2)
    {
        if(left[i] <= right[j])
        {
            a[k] = left[i];
            i++;
        }
        else
        {
            a[k] = right[j];
            j++;
        }
        k++;
    }

    // Copy remaining elements of left[]
    while(i < n1)
    {
        a[k] = left[i];
        i++;
        k++;
    }

    // Copy remaining elements of right[]
    while(j < n2)
    {
        a[k] = right[j];
        j++;
        k++;
    }
}

void mergeSort(int a[], int l, int r)
{
    int m;

    if(l < r)
    {
        m = (l + r) / 2;

        mergeSort(a, l, m);       // left half
        mergeSort(a, m + 1, r);   // right half

        merge(a, l, m, r);        // merge both halves
    }
}

void main()
{
    int a[20], n, i;

    clrscr();

    printf("Enter how many elements: ");
    scanf("%d", &n);

    printf("Enter %d elements:\n", n);
    for(i = 0; i < n; i++)
        scanf("%d", &a[i]);

    mergeSort(a, 0, n - 1);

    printf("\nSorted Array: ");
    for(i = 0; i < n; i++)
        printf("%d ", a[i]);

    getch();
}
