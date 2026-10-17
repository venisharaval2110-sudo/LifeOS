values <- c(10, 20, 30, 40,50,60,70)
labels <- c("A", "B", "C", "D")
colors <- rainbow(length(values))
pie(values,
    labels = labels,
    col = colors,
    main = "Rainbow Pie Chart")